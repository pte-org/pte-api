package com.pte.tenancy.internal.service;

import com.pte.tenancy.domain.Organization;
import com.pte.tenancy.domain.enums.OrganizationStatus;
import com.pte.tenancy.internal.dto.request.OnboardTenantRequest;
import com.pte.tenancy.internal.exception.TenantTaxCodeAlreadyUsedException;
import com.pte.tenancy.internal.repository.OrganizationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * P2 (2-6, DS-02b): a tax code is normalized (every non-alphanumeric character removed, upper case) before the
 * duplicate check and before it is stored, so {@code 0101234567} and {@code 0101-234-567} are the same code.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class OrganizationLifecycleServiceTaxCodeTest {

    @Mock
    private OrganizationRepository organizationRepository;

    private OrganizationLifecycleService service;

    @BeforeEach
    void setUp() {
        service = new OrganizationLifecycleService(organizationRepository, null, null, null,
                com.pte.TestClocks.fixed());
        when(organizationRepository.save(any(Organization.class))).thenAnswer(invocation -> {
            Organization saved = invocation.getArgument(0);
            saved.setPublicId(UUID.randomUUID());
            return saved;
        });
    }

    @Test
    void onboardStoresTheNormalizedTaxCode() {
        service.onboard(new OnboardTenantRequest("new-school", "New School", "SCHOOL", " 0101-234 567 ",
                "starter", 100));

        ArgumentCaptor<Organization> saved = ArgumentCaptor.forClass(Organization.class);
        verify(organizationRepository).save(saved.capture());
        assertThat(saved.getValue().getTaxCode()).isEqualTo("0101234567");
    }

    @Test
    void lowerCaseLettersAndSeparatorsAreNormalizedToUpperCaseAlphanumerics() {
        service.onboard(new OnboardTenantRequest("new-school", "New School", "SCHOOL", "ab.12/cd",
                "starter", 100));

        ArgumentCaptor<Organization> saved = ArgumentCaptor.forClass(Organization.class);
        verify(organizationRepository).save(saved.capture());
        assertThat(saved.getValue().getTaxCode()).isEqualTo("AB12CD");
    }

    @Test
    void aDashedSpellingOfAnExistingTaxCodeIsADuplicate() {
        when(organizationRepository.existsByTaxCodeAndStatusInAndPublicIdNot(eq("0101234567"), any(), any()))
                .thenReturn(true);

        assertThatThrownBy(() -> service.onboard(new OnboardTenantRequest("new-school", "New School", "SCHOOL",
                "0101-234-567", "starter", 100)))
                .isInstanceOf(TenantTaxCodeAlreadyUsedException.class);
        verify(organizationRepository, never()).save(any());
    }

    @Test
    void submitApplicationStoresTheNormalizedTaxCode() {
        when(organizationRepository.saveAndFlush(any(Organization.class))).thenAnswer(i -> i.getArgument(0));

        Organization application = service.submitApplication("New School", "SCHOOL", "new-school", "0101-234-567",
                "contact@school.example", null);

        assertThat(application.getTaxCode()).isEqualTo("0101234567");
        assertThat(application.getStatus()).isEqualTo(OrganizationStatus.PENDING);
    }
}
