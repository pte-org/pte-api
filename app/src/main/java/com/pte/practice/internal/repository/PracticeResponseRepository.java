package com.pte.practice.internal.repository;

import com.pte.practice.internal.domain.PracticeResponse;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Collection;
import java.util.UUID;

public interface PracticeResponseRepository extends JpaRepository<PracticeResponse, Long> {

    Optional<PracticeResponse> findByIdAndDeletedFalse(Long id);

    Optional<PracticeResponse> findByPublicIdAndDeletedFalse(UUID publicId);

    List<PracticeResponse> findByPracticeSessionIdAndDeletedFalseOrderByOrderIndexAsc(Long practiceSessionId);

    List<PracticeResponse> findByPracticeSessionIdInAndDeletedFalseOrderByPracticeSessionIdAscOrderIndexAsc(
            Collection<Long> practiceSessionIds);

    Optional<PracticeResponse> findByPublicIdAndPracticeSessionIdAndDeletedFalse(
            UUID publicId, Long practiceSessionId);

    /** AI submissions the student started since {@code since}; the per-user rate limit reads this. */
    @Query("""
            select count(item) from PracticeResponse item, PracticeSession owner
             where item.practiceSessionId = owner.id
               and owner.studentPublicId = :studentPublicId
               and item.scoringRequestedAt > :since
            """)
    long countScoringRequestsSince(@Param("studentPublicId") UUID studentPublicId, @Param("since") Instant since);

    /**
     * Questions this student has already answered in any practice session, so a new session puts the unanswered ones
     * first ("Luyện tiếp" lands on a question not done yet). Questions only drawn into a skipped or discarded
     * session do not count.
     */
    @Query("""
            select distinct item.sourceQuestionPublicId from PracticeResponse item, PracticeSession owner
             where item.practiceSessionId = owner.id
               and owner.studentPublicId = :studentPublicId
               and item.taskCode in :taskCodes
               and item.sourceQuestionPublicId is not null
               and item.status = com.pte.practice.internal.domain.enums.PracticeResponseStatus.ANSWERED
               and item.deleted = false
            """)
    List<UUID> findSeenSourceQuestionIds(@Param("studentPublicId") UUID studentPublicId,
            @Param("taskCodes") Collection<String> taskCodes);

    List<PracticeResponse> findByPracticeSessionIdInAndDeletedFalse(Collection<Long> practiceSessionIds);

    /** {@code [publicId, savedPayload]} of the given items whose answer is saved, outside discarded sessions. */
    @Query("""
            select item.publicId, item.savedPayload from PracticeResponse item, PracticeSession owner
             where item.practiceSessionId = owner.id
               and item.publicId in :itemPublicIds
               and item.savedPayload is not null
               and item.deleted = false
               and owner.deleted = false
               and owner.status <> com.pte.practice.internal.domain.enums.PracticeSessionStatus.DISCARDED
            """)
    List<Object[]> findLivePayloadsByPublicIds(@Param("itemPublicIds") Collection<UUID> itemPublicIds);

    /**
     * Distinct questions the student has answered in practice, per task code: {@code [taskCode, count]} rows. Mock test
     * answers are left out: the catalog shows how far each task type has been practised, and a mock test keeps its own
     * results. A session from before kinds (null) counts as practice.
     */
    @Query("""
            select item.taskCode, count(distinct item.sourceQuestionPublicId) from PracticeResponse item, PracticeSession owner
             where item.practiceSessionId = owner.id
               and owner.studentPublicId = :studentPublicId
               and (owner.kind is null or owner.kind <> com.pte.practice.internal.domain.enums.PracticeSessionKind.MOCK_TEST)
               and item.status = com.pte.practice.internal.domain.enums.PracticeResponseStatus.ANSWERED
               and item.sourceQuestionPublicId is not null
               and item.deleted = false
             group by item.taskCode
            """)
    List<Object[]> countAnsweredSourceQuestionsByTaskCode(@Param("studentPublicId") UUID studentPublicId);

    /**
     * Mean score (0-100) per task code over the latest scored answer of each question, and the distinct questions
     * behind it: {@code [taskCode, average, scoredQuestionCount]} rows. Answering a question again replaces its
     * earlier score, so the mean follows the student's current level and can reach 100; an answer with no source
     * question has no later attempt to replace it and always counts. Mock test answers are left out on both sides, as
     * in {@link #countAnsweredSourceQuestionsByTaskCode}: a later mock answer must not hide a practice one either.
     */
    @Query("""
            select item.taskCode, avg(coalesce(item.aiScore, item.objectiveScore)),
                   count(distinct item.sourceQuestionPublicId)
              from PracticeResponse item, PracticeSession owner
             where item.practiceSessionId = owner.id
               and owner.studentPublicId = :studentPublicId
               and (owner.kind is null or owner.kind <> com.pte.practice.internal.domain.enums.PracticeSessionKind.MOCK_TEST)
               and item.status = com.pte.practice.internal.domain.enums.PracticeResponseStatus.ANSWERED
               and coalesce(item.aiScore, item.objectiveScore) is not null
               and item.deleted = false
               and not exists (
                   select 1 from PracticeResponse newer, PracticeSession newerOwner
                    where newer.practiceSessionId = newerOwner.id
                      and newerOwner.studentPublicId = :studentPublicId
                      and (newerOwner.kind is null or newerOwner.kind <> com.pte.practice.internal.domain.enums.PracticeSessionKind.MOCK_TEST)
                      and newer.taskCode = item.taskCode
                      and newer.sourceQuestionPublicId = item.sourceQuestionPublicId
                      and newer.status = com.pte.practice.internal.domain.enums.PracticeResponseStatus.ANSWERED
                      and coalesce(newer.aiScore, newer.objectiveScore) is not null
                      and newer.deleted = false
                      and (coalesce(newer.answeredAt, newer.createdAt) > coalesce(item.answeredAt, item.createdAt)
                           or (coalesce(newer.answeredAt, newer.createdAt) = coalesce(item.answeredAt, item.createdAt)
                               and newer.id > item.id)))
             group by item.taskCode
            """)
    List<Object[]> averageScoreByTaskCode(@Param("studentPublicId") UUID studentPublicId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select item from PracticeResponse item
             where item.publicId = :publicId
               and item.practiceSessionId = :practiceSessionId
               and item.deleted = false
            """)
    Optional<PracticeResponse> findWithLockByPublicIdAndPracticeSessionId(
            @Param("publicId") UUID publicId, @Param("practiceSessionId") Long practiceSessionId);

    /** The session's items still awaiting a score, locked so recovery writes cannot race the worker or a retry. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select item from PracticeResponse item
             where item.practiceSessionId = :practiceSessionId
               and item.deleted = false
               and item.scoringStatus = com.pte.practice.internal.domain.enums.PracticeScoringStatus.SCORING
             order by item.orderIndex
            """)
    List<PracticeResponse> findScoringForUpdate(@Param("practiceSessionId") Long practiceSessionId);

    /** Audio prompt files among {@code refs} pinned into any practice answer. */
    @Query("select item.audioPromptRef from PracticeResponse item where item.audioPromptRef in :refs")
    List<UUID> findPinnedAudioPromptRefs(@Param("refs") Collection<UUID> refs);

    /** Image prompt files among {@code refs} pinned into any practice answer. */
    @Query("select item.imagePromptRef from PracticeResponse item where item.imagePromptRef in :refs")
    List<UUID> findPinnedImagePromptRefs(@Param("refs") Collection<UUID> refs);
}
