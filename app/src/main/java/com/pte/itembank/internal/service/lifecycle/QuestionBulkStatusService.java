package com.pte.itembank.internal.service.lifecycle;

import com.pte.itembank.domain.enums.QuestionStatus;
import com.pte.itembank.dto.request.BulkQuestionRequest;
import com.pte.itembank.dto.response.BulkQuestionResult;
import com.pte.itembank.internal.constant.ItembankConstants;
import com.pte.itembank.internal.exception.QuestionValidationException;
import com.pte.itembank.internal.repository.QuestionRepository;
import com.pte.shared.exception.DomainException;
import com.pte.shared.security.CurrentUser;
import com.pte.shared.security.SecurityRoles;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Moves many questions one review step at once through the single step, so each passes the same rights, status,
 * content and media checks. Not transactional on purpose: every question moves in its own transaction, and one
 * refused question is reported and skipped instead of undoing the others.
 */
@Service
public class QuestionBulkStatusService {

    private final QuestionLifecycleService lifecycleService;
    private final QuestionRepository questionRepository;

    public QuestionBulkStatusService(QuestionLifecycleService lifecycleService, QuestionRepository questionRepository) {
        this.lifecycleService = lifecycleService;
        this.questionRepository = questionRepository;
    }

    /**
     * Drafts go for approval. "All" means the drafts the caller sees: their own (academic staff also keep ownerless
     * legacy ones).
     */
    public BulkQuestionResult submitForApproval(BulkQuestionRequest request, CurrentUser caller) {
        return run(request, QuestionStatus.DRAFT, caller, publicId -> lifecycleService.submitApproval(publicId, caller));
    }

    /** Questions waiting for approval are approved; the caller's role is checked by the controller, as for one. */
    public BulkQuestionResult approve(BulkQuestionRequest request, CurrentUser caller) {
        return run(request, QuestionStatus.PENDING_APPROVAL, null, publicId -> lifecycleService.approve(publicId, caller));
    }

    /** {@code author} narrows "all" to the drafts that person may submit; null keeps every question at the step. */
    private BulkQuestionResult run(BulkQuestionRequest request, QuestionStatus from, CurrentUser author,
            Consumer<UUID> step) {
        UUID owner = author == null ? null : author.userId();
        boolean ownerless = owner != null && author.hasRole(SecurityRoles.ACADEMIC_STAFF);
        int done = 0;
        List<BulkQuestionResult.Skipped> skipped = new ArrayList<>();
        for (UUID publicId : targets(request, from, owner, ownerless)) {
            try {
                step.accept(publicId);
                done++;
            } catch (DomainException refused) {
                skipped.add(new BulkQuestionResult.Skipped(publicId, refused.getCode()));
            } catch (AccessDeniedException denied) {
                skipped.add(new BulkQuestionResult.Skipped(publicId, denied.getMessage()));
            }
        }
        // Counted after the run: what still waits at this step, less the ones just refused, is past the cap.
        long waiting = owner == null ? questionRepository.countByDeletedFalseAndStatus(from)
                : questionRepository.countDraftsOf(owner, ownerless);
        long remaining = request.all() ? Math.max(0, waiting - skipped.size()) : 0;
        return new BulkQuestionResult(done, List.copyOf(skipped), remaining);
    }

    private List<UUID> targets(BulkQuestionRequest request, QuestionStatus from, UUID owner, boolean ownerless) {
        if (request.all()) {
            PageRequest page = PageRequest.of(0, ItembankConstants.BULK_STATUS_MAX);
            return owner == null ? questionRepository.findPublicIdsByStatus(from, page)
                    : questionRepository.findDraftPublicIdsOf(owner, ownerless, page);
        }
        if (request.publicIds() == null || request.publicIds().isEmpty()) {
            throw new QuestionValidationException(ItembankConstants.BULK_TARGET_REQUIRED);
        }
        return request.publicIds().stream().distinct().toList();
    }
}
