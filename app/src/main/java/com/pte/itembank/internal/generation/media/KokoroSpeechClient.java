package com.pte.itembank.internal.generation.media;

import com.pte.shared.ai.AiBinding;
import com.pte.shared.ai.AiCallMonitor;
import com.pte.shared.ai.AiConnection;
import com.pte.shared.ai.AiConnections;
import com.pte.shared.ai.AiFeature;
import com.pte.itembank.internal.generation.config.QuestionGenerationProperties;
import com.pte.itembank.internal.generation.llm.LlmFailureType;
import com.pte.itembank.internal.generation.llm.LlmProviderException;
import com.pte.itembank.internal.generation.stop.GenerationStop;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.http.HttpClient;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Kokoro text-to-speech through its OpenAI-compatible {@code POST /v1/audio/speech}. Nothing is called until the
 * first {@link #synthesize}; the transcript and the key never reach a log line.
 */
@Component
public class KokoroSpeechClient {

    private static final Logger LOG = LoggerFactory.getLogger(KokoroSpeechClient.class);
    private static final String SPEECH_PATH = "/v1/audio/speech";
    private static final String MODEL = "kokoro";
    private static final String FORMAT = "wav";
    private static final int HTTP_UNAUTHORIZED = 401;
    private static final int HTTP_FORBIDDEN = 403;
    private static final long MAX_RESPONSE_BYTES = 25L * 1024 * 1024;

    private final QuestionGenerationProperties.Kokoro kokoro;
    private final RestClient client;
    /** The speech provider the admin bound; null in tests, where the deployment values are used. */
    private final AiConnections connections;
    /** Where each call's outcome goes, for the AI admin page; null in tests. */
    private final AiCallMonitor monitor;

    @Autowired
    public KokoroSpeechClient(QuestionGenerationProperties properties, RestClient.Builder builder,
                              AiConnections connections, AiCallMonitor monitor) {
        this.kokoro = properties.getKokoro();
        this.client = withTimeouts(properties.getKokoro(), builder);
        this.connections = connections;
        this.monitor = monitor;
    }

    /** Test seam: a ready {@link RestClient} (for example one bound to a mock server). */
    KokoroSpeechClient(QuestionGenerationProperties properties, RestClient client) {
        this(properties, client, null);
    }

    /** Test seam: a ready {@link RestClient} and a monitor to read the reported outcomes from. */
    KokoroSpeechClient(QuestionGenerationProperties properties, RestClient client, AiCallMonitor monitor) {
        this(properties, client, null, monitor);
    }

    /** Test seam: bound connections (main and backup) instead of the deployment values. */
    KokoroSpeechClient(QuestionGenerationProperties properties, RestClient client, AiConnections connections,
                       AiCallMonitor monitor) {
        this.kokoro = properties.getKokoro();
        this.client = client;
        this.connections = connections;
        this.monitor = monitor;
    }

    private static RestClient withTimeouts(QuestionGenerationProperties.Kokoro kokoro, RestClient.Builder builder) {
        HttpClient http = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(kokoro.getTimeout())
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(kokoro.getTimeout());
        return builder.requestFactory(factory).build();
    }

    /**
     * WAV bytes for {@code text} spoken by {@code voice} at {@code speed}. When the main Kokoro fails, the backup Kokoro
     * the admin set reads it instead. How the call went is reported to the monitor, so the AI admin page shows whether
     * the voice works or runs on its backup; a job stopped by a person tries no backup.
     */
    public byte[] synthesize(String text, String voice, double speed) {
        AiBinding binding = connections == null ? null
                : connections.resolve(AiFeature.SPEECH_SYNTHESIS).orElse(null);
        String base = binding == null ? kokoro.getBaseUrl() : binding.primary().baseUrl();
        String key = binding == null ? kokoro.getApiKey() : binding.primary().apiKey();
        try {
            byte[] audio = speak(text, voice, speed, base, key);
            record(AiCallMonitor.Outcome.OK, null);
            return audio;
        } catch (LlmProviderException failure) {
            GenerationStop.throwIfRequested(); // a stopped job asks nobody else
            if (binding == null || !binding.hasBackup()) {
                record(AiCallMonitor.Outcome.FAILED, failure.getType().code());
                throw failure;
            }
            LOG.warn("Kokoro failed, using the backup: provider={}, code={}", binding.primary().providerName(),
                    failure.getType().code());
            return speakOnBackup(binding.backup(), text, voice, speed, failure);
        }
    }

    private byte[] speakOnBackup(AiConnection backup, String text, String voice, double speed,
                                 LlmProviderException mainFailure) {
        try {
            byte[] audio = speak(text, voice, speed, backup.baseUrl(), backup.apiKey());
            record(AiCallMonitor.Outcome.FALLBACK_USED, mainFailure.getType().code());
            return audio;
        } catch (LlmProviderException backupFailure) {
            record(AiCallMonitor.Outcome.FAILED, backupFailure.getType().code());
            throw backupFailure;
        }
    }

    private void record(AiCallMonitor.Outcome outcome, String code) {
        if (monitor != null) {
            monitor.record(AiFeature.SPEECH_SYNTHESIS, outcome, code);
        }
    }

    private byte[] speak(String text, String voice, double speed, String base, String key) {
        if (base == null || base.isBlank() || key == null || key.isBlank()) {
            throw new LlmProviderException(LlmFailureType.UNAVAILABLE);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", MODEL);
        body.put("input", text);
        body.put("voice", voice);
        body.put("speed", speed);
        body.put("response_format", FORMAT);
        try {
            byte[] audio = client.post()
                    .uri(trimTrailingSlash(base) + SPEECH_PATH)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + key)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .onStatus(status -> status.isError(), (request, response) -> {
                        throw new LlmProviderException(classify(response.getStatusCode().value()));
                    })
                    .body(byte[].class);
            if (audio == null || audio.length == 0 || audio.length > MAX_RESPONSE_BYTES) {
                throw new LlmProviderException(LlmFailureType.EMPTY_RESPONSE);
            }
            return WavHeaders.normalize(audio);
        } catch (LlmProviderException failure) {
            throw failure;
        } catch (RestClientException failure) {
            GenerationStop.throwIfRequested(); // stopped by a person, not a speech outage
            LOG.warn("Kokoro call failed: errorType={}", failure.getClass().getSimpleName());
            throw new LlmProviderException(LlmFailureType.UNAVAILABLE);
        }
    }

    private static LlmFailureType classify(int status) {
        if (status == HTTP_UNAUTHORIZED || status == HTTP_FORBIDDEN) {
            return LlmFailureType.AUTH;
        }
        return status >= 500 || status == 429 ? LlmFailureType.UNAVAILABLE : LlmFailureType.REJECTED;
    }

    private static String trimTrailingSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
