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
import java.util.Base64;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class PictureProbeTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10};

    private HttpServer server;
    private final AtomicReference<String> lastPath = new AtomicReference<>();
    private volatile int status = 200;
    private volatile String body = "{}";
    private PictureProbe probe;
    private ProbeTarget target;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            lastPath.set(exchange.getRequestURI().getPath());
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        String base = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1/";
        probe = new PictureProbe(HttpClient.newHttpClient(), JsonMapper.builder().build(), Clock.systemUTC());
        target = new ProbeTarget(AiProviderKind.OPENAI_COMPATIBLE, base, null, "k", "Capstone-backup");
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void aModelThatDrawsPassesWhateverItIsCalled() {
        body = "{\"data\":[{\"b64_json\":\"" + Base64.getEncoder().encodeToString(PNG) + "\"}]}";

        ProbeResult result = probe.test(target);

        assertThat(result.ok()).isTrue();
        assertThat(result.servedModel()).isEqualTo("Capstone-backup");
        assertThat(lastPath.get()).isEqualTo("/v1/images/generations");
    }

    @Test
    void aLinkToThePictureAlsoPasses() {
        body = "{\"data\":[{\"url\":\"https://cdn.example.test/p.png\"}]}";

        assertThat(probe.test(target).ok()).isTrue();
    }

    @Test
    void anAnswerWithoutAPictureFails() {
        body = "{\"data\":[{\"b64_json\":\"" + Base64.getEncoder().encodeToString("hello".getBytes()) + "\"}]}";
        assertThat(probe.test(target).failureCode()).isEqualTo("NO_PICTURE");

        body = "{\"choices\":[{\"message\":{\"content\":\"OK\"}}]}";
        assertThat(probe.test(target).failureCode()).isEqualTo("NO_PICTURE");
    }

    @Test
    void statusCodesMapToFailureCodes() {
        status = 401;
        assertThat(probe.test(target).failureCode()).isEqualTo("UNAUTHORIZED");
        status = 400;
        assertThat(probe.test(target).failureCode()).isEqualTo("NO_PICTURE");
        status = 503;
        assertThat(probe.test(target).failureCode()).isEqualTo("UNAVAILABLE");
    }
}
