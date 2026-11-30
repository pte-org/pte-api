package com.pte.aiconfig.internal.service;

import com.pte.aiconfig.AiConnectionsService;
import com.pte.aiconfig.internal.constant.AiConfigConstants;
import com.pte.aiconfig.internal.domain.AiFeatureBinding;
import com.pte.aiconfig.internal.domain.AiProvider;
import com.pte.aiconfig.internal.dto.ProviderRequest;
import com.pte.aiconfig.internal.dto.ProviderResponse;
import com.pte.aiconfig.internal.exception.AiConfigException;
import com.pte.aiconfig.internal.probe.ProbeResult;
import com.pte.aiconfig.internal.probe.ProbeTarget;
import com.pte.aiconfig.internal.repository.AiConfigRevisionRepository;
import com.pte.aiconfig.internal.repository.AiFeatureBindingRepository;
import com.pte.aiconfig.internal.repository.AiProviderRepository;
import com.pte.aiconfig.internal.snapshot.ProviderKeyCodec;
import com.pte.identity.IdentityService;
import com.pte.shared.ai.AiProviderKind;
import com.pte.shared.audit.AuditLogService;
import com.pte.shared.security.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Adds, edits and removes providers. A new address, region or key is only stored after the admin's password is
 * confirmed and a live test with those values passes; the key is sealed before it touches the entity and the audit
 * entry says "api_key: changed", never the value.
 */
@Service
public class ProviderCommandService {

    private final AiProviderRepository providers;
    private final AiFeatureBindingRepository bindings;
    private final AiConfigRevisionRepository revisions;
    private final ProviderKeyCodec keys;
    private final ProviderTestService tests;
    private final IdentityService identity;
    private final AuditLogService audit;
    private final AiConnectionsService connections;
    private final ProviderQueryService queries;

    public ProviderCommandService(AiProviderRepository providers, AiFeatureBindingRepository bindings,
                                  AiConfigRevisionRepository revisions, ProviderKeyCodec keys, ProviderTestService tests,
                                  IdentityService identity, AuditLogService audit, AiConnectionsService connections,
                                  ProviderQueryService queries) {
        this.providers = providers;
        this.bindings = bindings;
        this.revisions = revisions;
        this.keys = keys;
        this.tests = tests;
        this.identity = identity;
        this.audit = audit;
        this.connections = connections;
        this.queries = queries;
    }

    @Transactional
    public ProviderResponse create(ProviderRequest request, CurrentUser caller) {
        requireSealing();
        if (providers.existsByNameIgnoreCaseAndDeletedFalse(request.name().strip())) {
            throw new AiConfigException(HttpStatus.CONFLICT, AiConfigConstants.AI_PROVIDER_NAME_TAKEN);
        }
        requireFieldsFor(request.kind(), request.baseUrl(), request.region());
        confirm(caller, request.currentPassword(), new ProbeTarget(request.kind(), request.baseUrl(), request.region(),
                request.apiKey(), request.testModel()));
        AiProvider provider = new AiProvider();
        provider.setName(request.name().strip());
        provider.setKind(request.kind());
        provider.setBaseUrl(blankToNull(request.baseUrl()));
        provider.setRegion(blankToNull(request.region()));
        keys.store(provider, request.apiKey());
        AiProvider saved = providers.save(provider);
        changed(caller, saved, AiConfigConstants.AUDIT_CREATED, describe(saved, request.apiKey() != null));
        return queries.toResponse(saved);
    }

    @Transactional
    public ProviderResponse update(UUID providerId, ProviderRequest request, CurrentUser caller) {
        requireSealing();
        AiProvider provider = require(providerId);
        if (request.kind() != provider.getKind()) {
            throw new AiConfigException(HttpStatus.BAD_REQUEST, AiConfigConstants.AI_PROVIDER_FIELDS_INVALID);
        }
        String name = request.name().strip();
        if (!name.equalsIgnoreCase(provider.getName()) && providers.existsByNameIgnoreCaseAndDeletedFalse(name)) {
            throw new AiConfigException(HttpStatus.CONFLICT, AiConfigConstants.AI_PROVIDER_NAME_TAKEN);
        }
        String baseUrl = request.baseUrl() == null ? provider.getBaseUrl() : blankToNull(request.baseUrl());
        String region = request.region() == null ? provider.getRegion() : blankToNull(request.region());
        boolean keyChanged = request.apiKey() != null;
        requireFieldsFor(provider.getKind(), baseUrl, region);
        if (keyChanged || !Objects.equals(baseUrl, provider.getBaseUrl())
                || !Objects.equals(region, provider.getRegion())) {
            String key = keyChanged ? request.apiKey() : keys.open(provider);
            confirm(caller, request.currentPassword(),
                    new ProbeTarget(provider.getKind(), baseUrl, region, key, testModel(provider, request)));
        }
        provider.setName(name);
        provider.setBaseUrl(baseUrl);
        provider.setRegion(region);
        if (keyChanged) {
            keys.store(provider, request.apiKey());
        }
        changed(caller, provider, AiConfigConstants.AUDIT_UPDATED, describe(provider, keyChanged));
        return queries.toResponse(provider);
    }

    @Transactional
    public void delete(UUID providerId, CurrentUser caller) {
        AiProvider provider = require(providerId);
        List<String> usedBy = bindings.findByProviderId(provider.getId()).stream()
                .map(binding -> binding.getFeature().name()).toList();
        if (!usedBy.isEmpty()) {
            throw new AiConfigException(HttpStatus.CONFLICT, AiConfigConstants.AI_PROVIDER_IN_USE, usedBy);
        }
        provider.setDeleted(true);
        changed(caller, provider, AiConfigConstants.AUDIT_DELETED, provider.getName());
    }

    private void confirm(CurrentUser caller, String password, ProbeTarget target) {
        if (!identity.verifyPassword(caller.userId(), password)) {
            throw new AiConfigException(HttpStatus.FORBIDDEN, AiConfigConstants.AI_REAUTH_FAILED);
        }
        ProbeResult result = tests.run(target);
        if (!result.ok()) {
            throw new AiConfigException(HttpStatus.BAD_REQUEST, AiConfigConstants.AI_PROVIDER_TEST_FAILED,
                    ProviderTestService.toResponse(result));
        }
    }

    /** The model a gateway is tested with: the request's, else the model a feature already uses on it. */
    private String testModel(AiProvider provider, ProviderRequest request) {
        if (provider.getKind() != AiProviderKind.OPENAI_COMPATIBLE || request.testModel() != null) {
            return request.testModel();
        }
        return bindings.findByProviderId(provider.getId()).stream().map(AiFeatureBinding::getModel)
                .filter(Objects::nonNull).findFirst().orElse(null);
    }

    private void changed(CurrentUser caller, AiProvider provider, String action, String summary) {
        revisions.bump();
        connections.invalidate();
        audit.record(caller, AiConfigConstants.AUDIT_AGGREGATE_PROVIDER, provider.getPublicId() == null ? null
                : provider.getPublicId().toString(), action, summary);
    }

    private static String describe(AiProvider provider, boolean keyChanged) {
        String summary = "name=" + provider.getName() + ", kind=" + provider.getKind() + ", baseUrl="
                + provider.getBaseUrl() + ", region=" + provider.getRegion();
        return keyChanged ? summary + ", " + AiConfigConstants.AUDIT_KEY_CHANGED : summary;
    }

    private static void requireFieldsFor(AiProviderKind kind, String baseUrl, String region) {
        boolean azure = kind == AiProviderKind.AZURE_SPEECH;
        boolean ok = azure ? region != null && !region.isBlank() && (baseUrl == null || baseUrl.isBlank())
                : baseUrl != null && !baseUrl.isBlank() && (region == null || region.isBlank());
        if (!ok) {
            throw new AiConfigException(HttpStatus.BAD_REQUEST, AiConfigConstants.AI_PROVIDER_FIELDS_INVALID);
        }
    }

    private void requireSealing() {
        if (!keys.canSeal()) {
            throw new AiConfigException(HttpStatus.CONFLICT, AiConfigConstants.AI_SECRETS_NOT_CONFIGURED);
        }
    }

    private AiProvider require(UUID providerId) {
        return providers.findByPublicIdAndDeletedFalse(providerId)
                .orElseThrow(() -> new AiConfigException(HttpStatus.NOT_FOUND, AiConfigConstants.AI_PROVIDER_NOT_FOUND));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
