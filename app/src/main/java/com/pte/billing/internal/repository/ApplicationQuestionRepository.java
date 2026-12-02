package com.pte.billing.internal.repository;

import com.pte.billing.domain.ApplicationQuestion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ApplicationQuestionRepository extends JpaRepository<ApplicationQuestion, Long> {

    List<ApplicationQuestion> findAllByDeletedFalseOrderBySortOrderAscIdAsc();

    List<ApplicationQuestion> findAllByDeletedFalseAndActiveTrueOrderBySortOrderAscIdAsc();

    Optional<ApplicationQuestion> findByPublicIdAndDeletedFalse(UUID publicId);

    long countByDeletedFalseAndActiveTrue();
}
