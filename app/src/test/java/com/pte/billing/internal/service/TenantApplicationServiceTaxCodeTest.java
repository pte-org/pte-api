package com.pte.billing.internal.service;

import com.pte.billing.BillingSettingsService;
import com.pte.billing.internal.dto.request.application.SubmitApplicationRequest;
import com.pte.billing.internal.exception.application.RequestedTaxCodeAlreadyUsedException;
import com.pte.identity.IdentityService;
import com.pte.tenancy.ApplicationLocationService;
import com.pte.tenancy.ApplicationProfile;
import com.pte.tenancy.TenancyService;
import com.pte.tenancy.domain.Organization;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** P2 (2-6, DS-02b): applications compare and store the normalized tax code (digits/letters only, upper case). */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TenantApplicationServiceTaxCodeTest {

    private static final ApplicationProfile PROFILE = new ApplicationProfile("01", "Hà Nội", "001", "Ba Đình",
            "24 Hoàng Hữ Nam", null);

    @Mock
    private TenancyService tenancyService;
    @Mock
    private IdentityService identityService;
    @Mock
    private PlatformSettingService platformSettingService;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private BillingSettingsService billingSettingsService;

    @Mock
    private ApplicationAnswerService applicationAnswerService;
    @Mock
    private ApplicationLocationService applicationLocationService;

    private TenantApplicationService service;

    @BeforeEach
    void setUp() {
        lenient().when(applicationLocationService.resolve(any(), any())).thenReturn(
                new ApplicationLocationService.ResolvedLocation("01", "Hà Nội", "001", "Ba Đình"));
        service = new TenantApplicationService(tenancyService, identityService, platformSettingService,
                eventPublisher, null, billingSettingsService,
                applicationAnswerService, applicationLocationService);
    }

    private SubmitApplicationRequest request(String taxCode) {
        return new SubmitApplicationRequest("Acme School", "SCHOOL", "acme", "contact@acme.example", null, taxCode,
                "01", "001", "24 Hoàng Hữ Nam", null);
    }

    @Test
    void aDashedSpellingOfAHeldTaxCodeIsRejected() {
        when(tenancyService.existsByTaxCode("0101234567")).thenReturn(true);

        assertThatThrownBy(() -> service.submit(request("0101-234-567")))
                .isInstanceOf(RequestedTaxCodeAlreadyUsedException.class);
        verify(tenancyService, never()).submitApplication(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void theApplicationIsSavedWithTheNormalizedTaxCode() {
        when(tenancyService.submitApplication(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(new Organization());

        service.submit(request(" 0101 234.567 "));

        verify(tenancyService).submitApplication("Acme School", "SCHOOL", "acme", "0101234567",
                "contact@acme.example", null, PROFILE);
    }
}
