package com.pte.billing.internal.dto.request.application;

import com.pte.billing.internal.constant.ApplicationQuestionConstants;
import com.pte.billing.internal.constant.BillingConstants;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Submitted publicly, no auth — see BillingConstants for why validation here is strict. */
public record SubmitApplicationRequest(
        @NotBlank(message = BillingConstants.ORG_NAME_REQUIRED)
        @Size(max = 255, message = BillingConstants.ORG_NAME_MAX)
        String orgName,

        @NotBlank(message = BillingConstants.ORG_TYPE_REQUIRED)
        @Size(max = 255, message = BillingConstants.ORG_TYPE_MAX)
        String orgType,

        @NotBlank(message = BillingConstants.REQUESTED_CODE_REQUIRED)
        @Pattern(regexp = "^[a-z0-9-]{3,32}$", message = BillingConstants.REQUESTED_CODE_INVALID)
        String requestedCode,

        @NotBlank(message = BillingConstants.CONTACT_EMAIL_REQUIRED)
        @Email(message = BillingConstants.CONTACT_EMAIL_INVALID)
        @Size(max = 255, message = BillingConstants.CONTACT_EMAIL_MAX)
        String contactEmail,

        @Size(max = 255, message = BillingConstants.CONTACT_PHONE_MAX)
        String contactPhone,

        @NotBlank(message = BillingConstants.TAX_CODE_REQUIRED)
        @Size(max = 64, message = BillingConstants.TAX_CODE_MAX)
        String taxCode,

        @NotBlank(message = BillingConstants.PROVINCE_REQUIRED)
        @Size(max = 16, message = BillingConstants.LOCATION_CODE_MAX)
        String provinceCode,

        @NotBlank(message = BillingConstants.WARD_REQUIRED)
        @Size(max = 16, message = BillingConstants.LOCATION_CODE_MAX)
        String wardCode,

        @NotBlank(message = BillingConstants.ADDRESS_REQUIRED)
        @Size(max = 255, message = BillingConstants.ADDRESS_MAX)
        String address,

        /** Answers to the active screening questions; the server decides which are required. */
        @Valid
        @Size(max = ApplicationQuestionConstants.ANSWERS_MAX, message = ApplicationQuestionConstants.ANSWERS_TOO_MANY)
        List<ApplicationAnswerRequest> answers) {
}
