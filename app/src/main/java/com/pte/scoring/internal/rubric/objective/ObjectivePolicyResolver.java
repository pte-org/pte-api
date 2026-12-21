package com.pte.scoring.internal.rubric.objective;

import com.pte.scoring.internal.rubric.service.RubricResolver;
import com.pte.scoring.rubric.ObjectiveRulePolicy;
import com.pte.scoring.rubric.RubricCatalog;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The answer-key rule policy an answer is scored with: the one of the rubric version pinned for it, else of the
 * ACTIVE version (the same order as trait scoring, {@link RubricResolver#resolveForExam}). A task type the catalog
 * does not know (a custom task reusing a standard screen) keeps the default policy. Scores are only pinned to ACTIVE
 * or RETIRED versions, which never change, so a version's policies are cached once read.
 */
@Service
public class ObjectivePolicyResolver {

    private record Key(UUID versionPublicId, String taskType) {
    }

    private final RubricResolver resolver;
    private final RubricCatalog catalog;
    private final Map<Key, ObjectiveRulePolicy> policies = new ConcurrentHashMap<>();

    public ObjectivePolicyResolver(RubricResolver resolver, RubricCatalog catalog) {
        this.resolver = resolver;
        this.catalog = catalog;
    }

    /** The policy of a pinned version; a null pin means the ACTIVE version. */
    public ObjectiveRulePolicy forVersion(UUID versionPublicId, String taskType) {
        if (taskType == null || catalog.find(taskType).isEmpty()) {
            return ObjectiveRulePolicy.DEFAULT;
        }
        UUID version = versionPublicId == null ? resolver.activeVersionPublicId() : versionPublicId;
        return policies.computeIfAbsent(new Key(version, taskType),
                key -> resolver.resolve(key.versionPublicId(), key.taskType()).objectivePolicy());
    }

    /** The version an exam answer is scored with; read it once per attempt, not once per answer. */
    public UUID examPin(UUID sessionPublicId, UUID examDefinitionPublicId) {
        return resolver.examPin(sessionPublicId, examDefinitionPublicId);
    }
}
