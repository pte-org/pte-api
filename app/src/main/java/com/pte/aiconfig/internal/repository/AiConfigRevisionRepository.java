package com.pte.aiconfig.internal.repository;

import com.pte.aiconfig.internal.domain.AiConfigRevision;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface AiConfigRevisionRepository extends JpaRepository<AiConfigRevision, Short> {

    @Query("SELECT r.revision FROM AiConfigRevision r WHERE r.id = 1")
    Long findCurrent();

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE AiConfigRevision r SET r.revision = r.revision + 1 WHERE r.id = 1")
    int increment();

    /** 0 when the row does not exist yet (a schema built by Hibernate instead of Flyway). */
    default long current() {
        Long revision = findCurrent();
        return revision == null ? 0L : revision;
    }

    /** Call inside the transaction that saves the change, so readers never see the new revision before the rows. */
    default void bump() {
        if (increment() == 0) {
            AiConfigRevision row = new AiConfigRevision();
            row.setId(AiConfigRevision.SINGLE_ROW_ID);
            row.setRevision(1L);
            save(row);
        }
    }
}
