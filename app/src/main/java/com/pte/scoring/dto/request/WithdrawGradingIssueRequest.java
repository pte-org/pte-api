package com.pte.scoring.dto.request;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/** The examiner takes back one of their own open grading issues. */
public record WithdrawGradingIssueRequest(
        @NotNull UUID requestPublicId
) {}
