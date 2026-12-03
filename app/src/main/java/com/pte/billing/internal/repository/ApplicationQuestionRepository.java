package com.pte.billing.internal.repository;

import com.pte.billing.domain.ApplicationQuestion;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ApplicationQuestionRepository extends JpaRepository<ApplicationQuestion, Long> {

    List<ApplicationQuestion> findAllByDeletedFalseOrderBySortOrderAscIdAsc();

    List<ApplicationQuestion> findAllByDeletedFalseAndActiveTrueOrderBySortOrderAscIdAsc();

    Optional<ApplicationQuestion> findByPublicIdAndDeletedFalse(UUID publicId);

    /**
     * Every live question, locked for the rest of the transaction. Writers that depend on the whole list (the next
     * position, the cap on active questions, a swap of neighbours) read it through this so two admins acting at
     * once are serialized instead of both reading the same stale list.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select q from ApplicationQuestion q where q.deleted = false order by q.sortOrder asc, q.id asc")
    List<ApplicationQuestion> lockAllLive();
}
