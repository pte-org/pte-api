package com.pte.aiconfig.internal.probe;

import com.pte.shared.ai.AiProviderKind;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class ProviderProbeTest {

    private HttpServer server;
    private final AtomicReference<String> lastAuth = new AtomicReference<>();
    private final AtomicReference<String> lastPath = new AtomicReference<>();
    private volatile int status = 200;
    private volatile String body = "{}";
    private ProviderProbe probe;
    private String base;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            lastAuth.set(exchange.getRequestHeaders().getFirst("Authorization") != null
                    ? exchange.getRequestHeaders().getFirst("Authorization")
                    : exchange.getRequestHeaders().getFirst("Ocp-Apim-Subscription-Key"));
            lastPath.set(exchange.getRequestURI().getPath());
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        base = "http://127.0.0.1:" + server.getAddress().getPort();
        probe = new ProviderProbe(HttpClient.newHttpClient(), JsonMapper.builder().build(), base + "/%s/token",
                Clock.systemUTC());
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void aGatewayThatAnswersPassesAndReportsTheServedModel() {
        body = "{\"model\":\"Capstone-v2\",\"choices\":[{\"message\":{\"content\":\"OK\"}}]}";

        ProbeResult result = probe.test(new ProbeTarget(AiProviderKind.OPENAI_COMPATIBLE, base + "/v1/", null, "k-1", "m"));

        assertThat(result.ok()).isTrue();
        assertThat(result.servedModel()).isEqualTo("Capstone-v2");
        assertThat(lastPath.get()).isEqualTo("/v1/chat/completions");
        assertThat(lastAuth.get()).isEqualTo("Bearer k-1");
    }

    @Test
    void statusCodesMapToFailureCodes() {
        ProbeTarget target = new ProbeTarget(AiProviderKind.OPENAI_COMPATIBLE, base, null, "k", "m");
        status = 401;
        assertThat(probe.test(target).failureCode()).isEqualTo("UNAUTHORIZED");
        status = 404;
        assertThat(probe.test(target).failureCode()).isEqualTo("MODEL_NOT_FOUND");
        status = 503;
        assertThat(probe.test(target).failureCode()).isEqualTo("UNAVAILABLE");
        status = 200;
        body = "{\"choices\":[]}";
        assertThat(probe.test(target).failureCode()).isEqualTo("EMPTY_RESPONSE");
    }

    @Test
    void anUnreachableAddressFailsInsteadOfThrowing() {
        ProbeResult result = probe.test(new ProbeTarget(AiProviderKind.KOKORO, "http://127.0.0.1:1", null, null, null));

        assertThat(result.ok()).isFalse();
        assertThat(result.failureCode()).isEqualTo("UNREACHABLE");
    }

    @Test
    void azureIsTestedThroughItsRegionalTokenEndpointWithTheKeyHeader() {
        ProbeResult result = probe.test(new ProbeTarget(AiProviderKind.AZURE_SPEECH, null, "southeastasia", "az", null));

        assertThat(result.ok()).isTrue();
        assertThat(lastPath.get()).isEqualTo("/southeastasia/token");
        assertThat(lastAuth.get()).isEqualTo("az");
    }

    @Test
    void theModelListIsSortedAndAnUnreadableListIsUnavailable() {
        body = "{\"data\":[{\"id\":\"b-model\"},{\"id\":\"a-model\"},{\"id\":\"\"}]}";
        assertThat(probe.models(base, "k").models()).containsExactly("a-model", "b-model");

        body = "<html>";
        assertThat(probe.models(base, "k").available()).isFalse();
        status = 401;
        assertThat(probe.models(base, "k").available()).isFalse();
    }
}
