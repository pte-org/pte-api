package com.pte.scoring.internal.service;

import com.pte.scoring.domain.ScoringRubricVersion.RubricVersionStatus;
import com.pte.scoring.internal.rubric.repository.ScoringRubricVersionRepository;
import com.pte.scoring.internal.rubric.service.RubricResolver;
import com.pte.scoring.rubric.RubricCatalog;
import com.pte.scoring.rubric.TaskRubric;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Task rubrics as the ACTIVE rubric version describes them (scale and level texts of each trait), for the readers
 * that follow the version in use rather than an answer's pinned one: the AI prompt pages, question generation and
 * practice. Without an ACTIVE version (a fresh database) the code catalog is used, as before versions existed.
 */
@Component
public class ActiveRubricTasks {

    private final RubricCatalog catalog;
    private final ScoringRubricVersionRepository versions;
    private final RubricResolver resolver;

    public ActiveRubricTasks(RubricCatalog catalog, ScoringRubricVersionRepository versions, RubricResolver resolver) {
        this.catalog = catalog;
        this.versions = versions;
        this.resolver = resolver;
    }

    /** The task's rubric in the ACTIVE version, or the catalog's; empty for a task type the catalog does not know. */
    @Transactional(readOnly = true)
    public Optional<TaskRubric> find(String taskType) {
        Optional<TaskRubric> catalogTask = catalog.find(taskType);
        if (catalogTask.isEmpty()) {
            return catalogTask;
        }
        // Looked up first, so a database without an ACTIVE version falls back without throwing inside a transaction.
        return versions.findByStatus(RubricVersionStatus.ACTIVE)
                .map(active -> resolver.effectiveFor(active, taskType).effectiveTask())
                .or(() -> catalogTask);
    }
}
