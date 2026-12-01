package com.pte.aiconfig.internal.service;

import com.pte.aiconfig.internal.constant.AiConfigConstants;
import com.pte.aiconfig.internal.domain.AiProvider;
import com.pte.aiconfig.internal.dto.ModelListResponse;
import com.pte.aiconfig.internal.dto.ProbeResponse;
import com.pte.aiconfig.internal.dto.ProviderTestRequest;
import com.pte.aiconfig.internal.exception.AiConfigException;
import com.pte.aiconfig.internal.guard.ProviderAddressGuard;
import com.pte.aiconfig.internal.probe.AudioProbe;
import com.pte.aiconfig.internal.probe.ModelList;
import com.pte.aiconfig.internal.probe.PictureProbe;
import com.pte.aiconfig.internal.probe.ProbeResult;
import com.pte.aiconfig.internal.probe.ProbeTarget;
import com.pte.aiconfig.internal.probe.ProviderProbe;
import com.pte.aiconfig.internal.repository.AiProviderRepository;
import com.pte.aiconfig.internal.snapshot.ProviderKeyCodec;
import com.pte.shared.ai.AiProviderKind;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Connection tests and model lists. An address is checked by {@link ProviderAddressGuard} before any call; a refused
 * address is reported as a failed test, not an error, so the dialog can show it next to the field.
 */
@Service
public class ProviderTestService {

    private final AiProviderRepository providers;
    private final ProviderKeyCodec keys;
    private final ProviderAddressGuard guard;
    private final ProviderProbe probe;
    private final PictureProbe pictures;
    private final AudioProbe audios;

    public ProviderTestService(AiProviderRepository providers, ProviderKeyCodec keys, ProviderAddressGuard guard,
                               ProviderProbe probe, PictureProbe pictures, AudioProbe audios) {
        this.providers = providers;
        this.keys = keys;
        this.guard = guard;
        this.probe = probe;
        this.pictures = pictures;
        this.audios = audios;
    }

    /** Tests unsaved values, or a saved provider with any non-null field of the request taking precedence. */
    @Transactional(readOnly = true)
    public ProbeResponse test(ProviderTestRequest request) {
        ProbeTarget target = request.providerId() == null ? fromRequest(request) : merged(request);
        boolean picture = Boolean.TRUE.equals(request.picture());
        if (picture || Boolean.TRUE.equals(request.audio())) {
            if (target.kind() != AiProviderKind.OPENAI_COMPATIBLE) {
                throw new AiConfigException(HttpStatus.BAD_REQUEST, AiConfigConstants.AI_PROVIDER_FIELDS_INVALID);
            }
            ProbeResult refused = refusal(target);
            return toResponse(refused != null ? refused : picture ? pictures.test(target) : audios.test(target));
        }
        return toResponse(run(target));
    }

    @Transactional(readOnly = true)
    public ModelListResponse models(UUID providerId) {
        AiProvider provider = require(providerId);
        if (provider.getKind() != AiProviderKind.OPENAI_COMPATIBLE) {
            return new ModelListResponse(false, java.util.List.of());
        }
        try {
            guard.check(provider.getBaseUrl());
        } catch (AiConfigException ex) {
            return new ModelListResponse(false, java.util.List.of());
        }
        ModelList list = probe.models(provider.getBaseUrl(), keys.open(provider));
        return new ModelListResponse(list.available(), list.models());
    }

    /** The guard and the live call together: what a save must pass. */
    public ProbeResult run(ProbeTarget target) {
        ProbeResult refused = refusal(target);
        return refused != null ? refused : probe.test(target);
    }

    /** Throws on missing fields; a refused address comes back as a failed test, else null (go ahead). */
    private ProbeResult refusal(ProbeTarget target) {
        if (target.kind() == null) {
            throw new AiConfigException(HttpStatus.BAD_REQUEST, AiConfigConstants.AI_PROVIDER_FIELDS_INVALID);
        }
        if (target.kind() == AiProviderKind.OPENAI_COMPATIBLE && isBlank(target.model())) {
            throw new AiConfigException(HttpStatus.BAD_REQUEST, AiConfigConstants.AI_PROVIDER_TEST_MODEL_REQUIRED);
        }
        if (target.kind() != AiProviderKind.AZURE_SPEECH) {
            if (isBlank(target.baseUrl())) {
                throw new AiConfigException(HttpStatus.BAD_REQUEST, AiConfigConstants.AI_PROVIDER_FIELDS_INVALID);
            }
            try {
                guard.check(target.baseUrl());
            } catch (AiConfigException ex) {
                return ProbeResult.failed(0, AiConfigConstants.PROBE_ADDRESS_REFUSED);
            }
        } else if (isBlank(target.region())) {
            throw new AiConfigException(HttpStatus.BAD_REQUEST, AiConfigConstants.AI_PROVIDER_FIELDS_INVALID);
        }
        return null;
    }

    static ProbeResponse toResponse(ProbeResult result) {
        return new ProbeResponse(result.ok(), result.latencyMs(), result.failureCode(), result.servedModel());
    }

    private ProbeTarget fromRequest(ProviderTestRequest request) {
        return new ProbeTarget(request.kind(), request.baseUrl(), request.region(), request.apiKey(), request.model());
    }

    private ProbeTarget merged(ProviderTestRequest request) {
        AiProvider saved = require(request.providerId());
        return new ProbeTarget(saved.getKind(), pick(request.baseUrl(), saved.getBaseUrl()),
                pick(request.region(), saved.getRegion()), pick(request.apiKey(), keys.open(saved)), request.model());
    }

    private AiProvider require(UUID providerId) {
        return providers.findByPublicIdAndDeletedFalse(providerId)
                .orElseThrow(() -> new AiConfigException(HttpStatus.NOT_FOUND, AiConfigConstants.AI_PROVIDER_NOT_FOUND));
    }

    private static String pick(String override, String saved) {
        return isBlank(override) ? saved : override;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
