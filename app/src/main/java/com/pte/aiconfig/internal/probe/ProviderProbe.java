package com.pte.aiconfig.internal.probe;

import com.pte.aiconfig.internal.constant.AiConfigConstants;
import com.pte.shared.ai.AiProviderKind;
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
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * One cheap call that proves a provider answers with the given key (and model): a tiny chat completion for an
 * OpenAI-compatible gateway, a token request for Azure Speech, the voice list for Kokoro. Redirects are never
 * followed and no response body is ever returned or logged, since it may echo the key.
 */
@Component
public class ProviderProbe {

    private static final String AZURE_TOKEN_URL = "https://%s.api.cognitive.microsoft.com/sts/v1.0/issueToken";
    private static final String COMPLETIONS_PATH = "/chat/completions";
    private static final String MODELS_PATH = "/models";
    private static final String KOKORO_VOICES_PATH = "/v1/audio/voices";
    private static final String BEARER = "Bearer ";
    private static final String AZURE_KEY_HEADER = "Ocp-Apim-Subscription-Key";
    private static final int UNAUTHORIZED = 401;
    private static final int FORBIDDEN = 403;
    private static final int NOT_FOUND = 404;
    private static final int BAD_REQUEST = 400;
    private static final int SERVER_ERROR = 500;
    private static final int TOO_MANY = 429;

    private final HttpClient http;
    private final JsonMapper json;
    private final String azureTokenUrl;
    private final Clock clock;

    @Autowired
    public ProviderProbe(JsonMapper json, Clock clock) {
        this(HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofSeconds(AiConfigConstants.PROBE_TIMEOUT_SECONDS)).build(), json,
                AZURE_TOKEN_URL, clock);
    }

    public ProviderProbe(HttpClient http, JsonMapper json, String azureTokenUrl, Clock clock) {
        this.http = http;
        this.json = json;
        this.azureTokenUrl = azureTokenUrl;
        this.clock = clock;
    }

    public ProbeResult test(ProbeTarget target) {
        long started = clock.millis();
        try {
            HttpResponse<byte[]> response = http.send(request(target), HttpResponse.BodyHandlers.ofByteArray());
            long latency = clock.millis() - started;
            String failure = classify(response.statusCode(), target.kind());
            if (failure != null) {
                return ProbeResult.failed(latency, failure);
            }
            return target.kind() == AiProviderKind.OPENAI_COMPATIBLE ? completion(response.body(), latency, target)
                    : ProbeResult.ok(latency, null);
        } catch (IOException | IllegalArgumentException ex) {
            return ProbeResult.failed(clock.millis() - started, AiConfigConstants.PROBE_UNREACHABLE);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return ProbeResult.failed(clock.millis() - started, AiConfigConstants.PROBE_UNREACHABLE);
        }
    }

    /** The ids an OpenAI-compatible gateway lists, or {@code available=false} when they cannot be read. */
    public ModelList models(String baseUrl, String apiKey) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(trim(baseUrl) + MODELS_PATH))
                    .timeout(Duration.ofSeconds(AiConfigConstants.PROBE_TIMEOUT_SECONDS))
                    .header("Authorization", BEARER + apiKey).GET().build();
            HttpResponse<byte[]> response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() / 100 != 2) {
                return ModelList.unavailable();
            }
            TreeSet<String> ids = new TreeSet<>();
            for (JsonNode entry : json.readTree(response.body()).path("data")) {
                String id = entry.path("id").asString("");
                if (!id.isBlank() && ids.size() < AiConfigConstants.MODEL_LIST_CAP) {
                    ids.add(id);
                }
            }
            return ids.isEmpty() ? ModelList.unavailable() : new ModelList(true, List.copyOf(ids));
        } catch (IOException | IllegalArgumentException | JacksonException ex) {
            return ModelList.unavailable();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return ModelList.unavailable();
        }
    }

    private HttpRequest request(ProbeTarget target) {
        Duration timeout = Duration.ofSeconds(AiConfigConstants.PROBE_TIMEOUT_SECONDS);
        return switch (target.kind()) {
            case OPENAI_COMPATIBLE -> HttpRequest.newBuilder(URI.create(trim(target.baseUrl()) + COMPLETIONS_PATH))
                    .timeout(timeout).header("Authorization", BEARER + target.apiKey())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(completionBody(target.model()))))
                    .build();
            case AZURE_SPEECH -> HttpRequest.newBuilder(URI.create(azureTokenUrl.formatted(target.region())))
                    .timeout(timeout).header(AZURE_KEY_HEADER, target.apiKey())
                    .POST(HttpRequest.BodyPublishers.noBody()).build();
            case KOKORO -> {
                HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(trim(target.baseUrl()) + KOKORO_VOICES_PATH))
                        .timeout(timeout).GET();
                if (target.apiKey() != null && !target.apiKey().isBlank()) {
                    builder.header("Authorization", BEARER + target.apiKey());
                }
                yield builder.build();
            }
        };
    }

    private static Map<String, Object> completionBody(String model) {
        return Map.of("model", model, "stream", false, "max_tokens", AiConfigConstants.PROBE_MAX_TOKENS,
                "messages", List.of(Map.of("role", "system", "content", AiConfigConstants.PROBE_SYSTEM_PROMPT),
                        Map.of("role", "user", "content", AiConfigConstants.PROBE_USER_PROMPT)));
    }

    private ProbeResult completion(byte[] body, long latency, ProbeTarget target) {
        try {
            JsonNode root = json.readTree(body);
            if (!root.path("choices").path(0).isObject()) {
                return ProbeResult.failed(latency, AiConfigConstants.PROBE_EMPTY_RESPONSE);
            }
            String served = root.path("model").asString("");
            return ProbeResult.ok(latency, served.isBlank() ? target.model() : served);
        } catch (JacksonException ex) {
            return ProbeResult.failed(latency, AiConfigConstants.PROBE_EMPTY_RESPONSE);
        }
    }

    private static String classify(int status, AiProviderKind kind) {
        if (status / 100 == 2) {
            return null;
        }
        if (status == UNAUTHORIZED || status == FORBIDDEN) {
            return AiConfigConstants.PROBE_UNAUTHORIZED;
        }
        if (kind == AiProviderKind.OPENAI_COMPATIBLE && (status == NOT_FOUND || status == BAD_REQUEST)) {
            return AiConfigConstants.PROBE_MODEL_NOT_FOUND;
        }
        if (status == TOO_MANY || status >= SERVER_ERROR) {
            return AiConfigConstants.PROBE_UNAVAILABLE;
        }
        return AiConfigConstants.PROBE_REJECTED;
    }

    private static String trim(String url) {
        String stripped = url.strip();
        return stripped.endsWith("/") ? stripped.substring(0, stripped.length() - 1) : stripped;
    }
}
