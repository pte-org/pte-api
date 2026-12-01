package com.pte.aiconfig.internal.probe;

import com.pte.aiconfig.internal.constant.AiConfigConstants;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;

/**
 * Proves a model can draw: one real {@code POST /images/generations} on an OpenAI-compatible gateway, passed only when
 * the answer holds a picture (PNG, JPEG or WEBP bytes, or a link to one). A gateway may name no model as a picture
 * model and still draw (a 9router combo, a Codex model), so the name alone proves nothing. Each test is one paid
 * drawing, so it runs only when the admin asks. Redirects are never followed and no body is returned or logged.
 */
@Component
public class PictureProbe {

    private static final String IMAGES_PATH = "/images/generations";
    private static final String BEARER = "Bearer ";
    private static final int UNAUTHORIZED = 401;
    private static final int FORBIDDEN = 403;
    private static final int SERVER_ERROR = 500;
    private static final int TOO_MANY = 429;
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G'};
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final byte[] WEBP = {'R', 'I', 'F', 'F'};

    private final HttpClient http;
    private final JsonMapper json;
    private final Clock clock;

    @Autowired
    public PictureProbe(JsonMapper json, Clock clock) {
        this(HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofSeconds(AiConfigConstants.PROBE_TIMEOUT_SECONDS)).build(), json, clock);
    }

    public PictureProbe(HttpClient http, JsonMapper json, Clock clock) {
        this.http = http;
        this.json = json;
        this.clock = clock;
    }

    public ProbeResult test(ProbeTarget target) {
        long started = clock.millis();
        try {
            HttpResponse<byte[]> response = http.send(request(target), HttpResponse.BodyHandlers.ofByteArray());
            long latency = clock.millis() - started;
            String failure = classify(response.statusCode());
            return failure != null ? ProbeResult.failed(latency, failure) : picture(response.body(), latency, target);
        } catch (IOException | IllegalArgumentException ex) {
            return ProbeResult.failed(clock.millis() - started, AiConfigConstants.PROBE_UNREACHABLE);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return ProbeResult.failed(clock.millis() - started, AiConfigConstants.PROBE_UNREACHABLE);
        }
    }

    private HttpRequest request(ProbeTarget target) {
        Map<String, Object> body = Map.of("model", target.model(), "prompt", AiConfigConstants.PICTURE_PROBE_PROMPT,
                "n", 1, "size", AiConfigConstants.PICTURE_PROBE_SIZE);
        return HttpRequest.newBuilder(URI.create(trim(target.baseUrl()) + IMAGES_PATH))
                .timeout(Duration.ofSeconds(AiConfigConstants.PICTURE_PROBE_TIMEOUT_SECONDS))
                .header("Authorization", BEARER + target.apiKey())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(body)))
                .build();
    }

    private ProbeResult picture(byte[] body, long latency, ProbeTarget target) {
        try {
            JsonNode first = json.readTree(body).path("data").path(0);
            String encoded = first.path("b64_json").asString("");
            boolean drawn = !encoded.isBlank() ? isPicture(Base64.getMimeDecoder().decode(encoded))
                    : !first.path("url").asString("").isBlank();
            return drawn ? ProbeResult.ok(latency, target.model())
                    : ProbeResult.failed(latency, AiConfigConstants.PROBE_NO_PICTURE);
        } catch (JacksonException | IllegalArgumentException ex) {
            return ProbeResult.failed(latency, AiConfigConstants.PROBE_NO_PICTURE);
        }
    }

    private static boolean isPicture(byte[] bytes) {
        return startsWith(bytes, PNG) || startsWith(bytes, JPEG) || startsWith(bytes, WEBP);
    }

    private static boolean startsWith(byte[] bytes, byte[] magic) {
        if (bytes.length < magic.length) {
            return false;
        }
        for (int index = 0; index < magic.length; index++) {
            if (bytes[index] != magic[index]) {
                return false;
            }
        }
        return true;
    }

    /** A gateway refusing to draw (unknown model, a model that only writes) answers 400 or 404: no picture. */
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
        return AiConfigConstants.PROBE_NO_PICTURE;
    }

    private static String trim(String url) {
        String stripped = url.strip();
        return stripped.endsWith("/") ? stripped.substring(0, stripped.length() - 1) : stripped;
    }
}
