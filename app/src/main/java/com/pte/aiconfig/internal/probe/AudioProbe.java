package com.pte.aiconfig.internal.probe;

import com.pte.aiconfig.internal.constant.AiConfigConstants;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Proves a model can hear audio: it is sent a short bundled recording of a known sentence, in the same
 * {@code input_audio} shape practice speaking uses, and passes only when its transcript has the sentence's key words.
 * A model that only reads text answers without them, or refuses the audio part. Each test is one paid call, so it
 * runs only when the admin asks. Redirects are never followed and no body is returned or logged.
 */
@Component
public class AudioProbe {

    private static final String COMPLETIONS_PATH = "/chat/completions";
    private static final String BEARER = "Bearer ";
    private static final String SAMPLE = "aiconfig/audio-probe.wav";
    private static final int UNAUTHORIZED = 401;
    private static final int FORBIDDEN = 403;
    private static final int SERVER_ERROR = 500;
    private static final int TOO_MANY = 429;

    private final HttpClient http;
    private final JsonMapper json;
    private final Clock clock;
    private final String sample;

    @Autowired
    public AudioProbe(JsonMapper json, Clock clock) {
        this(HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofSeconds(AiConfigConstants.PROBE_TIMEOUT_SECONDS)).build(), json, clock,
                readSample());
    }

    public AudioProbe(HttpClient http, JsonMapper json, Clock clock, String sampleBase64) {
        this.http = http;
        this.json = json;
        this.clock = clock;
        this.sample = sampleBase64;
    }

    public ProbeResult test(ProbeTarget target) {
        long started = clock.millis();
        try {
            HttpResponse<byte[]> response = http.send(request(target), HttpResponse.BodyHandlers.ofByteArray());
            long latency = clock.millis() - started;
            String failure = classify(response.statusCode());
            return failure != null ? ProbeResult.failed(latency, failure) : heard(response.body(), latency, target);
        } catch (IOException | IllegalArgumentException ex) {
            return ProbeResult.failed(clock.millis() - started, AiConfigConstants.PROBE_UNREACHABLE);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return ProbeResult.failed(clock.millis() - started, AiConfigConstants.PROBE_UNREACHABLE);
        }
    }

    private HttpRequest request(ProbeTarget target) {
        List<Map<String, Object>> parts = List.of(
                Map.of("type", "input_audio", "input_audio", Map.of("data", sample, "format", "wav")),
                Map.of("type", "text", "text", AiConfigConstants.AUDIO_PROBE_USER_PROMPT));
        Map<String, Object> body = Map.of("model", target.model(), "stream", false, "temperature", 0,
                "messages", List.of(Map.of("role", "system", "content", AiConfigConstants.AUDIO_PROBE_SYSTEM_PROMPT),
                        Map.of("role", "user", "content", parts)));
        return HttpRequest.newBuilder(URI.create(trim(target.baseUrl()) + COMPLETIONS_PATH))
                .timeout(Duration.ofSeconds(AiConfigConstants.AUDIO_PROBE_TIMEOUT_SECONDS))
                .header("Authorization", BEARER + target.apiKey())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(body)))
                .build();
    }

    private ProbeResult heard(byte[] body, long latency, ProbeTarget target) {
        try {
            String text = json.readTree(body).path("choices").path(0).path("message").path("content").asString("")
                    .toLowerCase(Locale.ROOT);
            boolean heard = AiConfigConstants.AUDIO_PROBE_KEY_WORDS.stream().allMatch(words ->
                    words.stream().anyMatch(text::contains));
            return heard ? ProbeResult.ok(latency, target.model())
                    : ProbeResult.failed(latency, AiConfigConstants.PROBE_NO_AUDIO_SUPPORT);
        } catch (JacksonException ex) {
            return ProbeResult.failed(latency, AiConfigConstants.PROBE_NO_AUDIO_SUPPORT);
        }
    }

    /** A gateway refusing the audio part (unknown model, a model that only reads text) answers 400 or 404. */
    private static String classify(int status) {
        if (status / 100 == 2) {
            return null;
        }
        if (status == UNAUTHORIZED || status == FORBIDDEN) {
            return AiConfigConstants.PROBE_UNAUTHORIZED;
        }
        if (status == TOO_MANY || status >= SERVER_ERROR) {
            return AiConfigConstants.PROBE_UNAVAILABLE;
        }
        return AiConfigConstants.PROBE_NO_AUDIO_SUPPORT;
    }

    private static String readSample() {
        try (InputStream in = new ClassPathResource(SAMPLE).getInputStream()) {
            return Base64.getEncoder().encodeToString(in.readAllBytes());
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private static String trim(String url) {
        String stripped = url.strip();
        return stripped.endsWith("/") ? stripped.substring(0, stripped.length() - 1) : stripped;
    }
}
