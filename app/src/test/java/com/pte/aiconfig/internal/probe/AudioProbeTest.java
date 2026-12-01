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

class AudioProbeTest {

    private HttpServer server;
    private final AtomicReference<String> lastPath = new AtomicReference<>();
    private final AtomicReference<String> lastBody = new AtomicReference<>();
    private volatile int status = 200;
    private volatile String body = "{}";
    private AudioProbe probe;
    private ProbeTarget target;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            lastPath.set(exchange.getRequestURI().getPath());
            lastBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        String base = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
        probe = new AudioProbe(HttpClient.newHttpClient(), JsonMapper.builder().build(), Clock.systemUTC(), "UklGRg==");
        target = new ProbeTarget(AiProviderKind.OPENAI_COMPATIBLE, base, null, "k", "audio-model");
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private static String answer(String text) {
        return "{\"choices\":[{\"message\":{\"content\":\"" + text + "\"}}]}";
    }

    @Test
    void aModelThatWritesDownTheSentencePassesAndGetsTheAudioAsInputAudio() {
        body = answer("The library opens at 9 o'clock.");

        ProbeResult result = probe.test(target);

        assertThat(result.ok()).isTrue();
        assertThat(lastPath.get()).isEqualTo("/v1/chat/completions");
        assertThat(lastBody.get()).contains("\"input_audio\"").contains("\"format\":\"wav\"");
    }

    @Test
    void aModelThatDidNotHearTheRecordingFails() {
        body = answer("I cannot listen to audio.");
        assertThat(probe.test(target).failureCode()).isEqualTo("NO_AUDIO_SUPPORT");

        status = 400;
        body = "{}";
        assertThat(probe.test(target).failureCode()).isEqualTo("NO_AUDIO_SUPPORT");
    }

    @Test
    void statusCodesMapToFailureCodes() {
        status = 401;
        assertThat(probe.test(target).failureCode()).isEqualTo("UNAUTHORIZED");
        status = 503;
        assertThat(probe.test(target).failureCode()).isEqualTo("UNAVAILABLE");
    }
}
