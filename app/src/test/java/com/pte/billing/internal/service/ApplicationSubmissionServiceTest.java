package com.pte.billing.internal.service;

import com.pte.billing.internal.dto.request.application.ApplicationAnswerRequest;
import com.pte.billing.internal.dto.request.application.SubmitApplicationRequest;
import com.pte.billing.internal.exception.application.ApplicationAnswerInvalidException;
import com.pte.tenancy.ApplicationLocationService;
import com.pte.tenancy.ApplicationProfile;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ApplicationSubmissionServiceTest {

    @Mock
    private TenantApplicationService applicationService;
    @Mock
    private ApplicationAnswerService answerService;
    @Mock
    private ApplicationLocationService locationService;

    private ApplicationSubmissionService service;

    @BeforeEach
    void setUp() {
        service = new ApplicationSubmissionService(applicationService, answerService, locationService);
    }

    private static SubmitApplicationRequest request(List<ApplicationAnswerRequest> answers) {
        return new SubmitApplicationRequest("Acme School", "SCHOOL", "acme", "contact@acme.example", null,
                "0123456789", "1", "4", "  24 Hoàng Hữ Nam  ", answers);
    }

    @Test
    @DisplayName("the resolved location, trimmed address and answer snapshot reach the write")
    void passesTheProfileToTheWrite() {
        List<ApplicationAnswerRequest> answers = List.of(new ApplicationAnswerRequest(UUID.randomUUID(), "2015"));
        SubmitApplicationRequest request = request(answers);
        when(locationService.resolve("1", "4")).thenReturn(
                new ApplicationLocationService.ResolvedLocation("1", "Thành phố Hà Nội", "4", "Phường Ba Đình"));
        when(answerService.snapshot(answers)).thenReturn("[{\"answer\":\"2015\"}]");

        service.submit(request);

        verify(applicationService).submit(request, new ApplicationProfile("1", "Thành phố Hà Nội", "4",
                "Phường Ba Đình", "24 Hoàng Hữ Nam", "[{\"answer\":\"2015\"}]"));
    }

    @Test
    @DisplayName("an invalid answer is refused before anything is written")
    void invalidAnswerWritesNothing() {
        when(locationService.resolve(any(), any())).thenReturn(
                new ApplicationLocationService.ResolvedLocation("1", "Hà Nội", "4", "Ba Đình"));
        when(answerService.snapshot(any())).thenThrow(new ApplicationAnswerInvalidException(UUID.randomUUID(), "REQUIRED"));

        assertThatThrownBy(() -> service.submit(request(List.of())))
                .isInstanceOf(ApplicationAnswerInvalidException.class);
        verify(applicationService, never()).submit(any(), any());
    }

    @Test
    @DisplayName("a location that does not resolve is refused before anything is written")
    void unresolvedLocationWritesNothing() {
        when(locationService.resolve(any(), any())).thenThrow(new IllegalArgumentException("bad location"));

        assertThatThrownBy(() -> service.submit(request(List.of()))).isInstanceOf(IllegalArgumentException.class);
        verify(answerService, never()).snapshot(any());
        verify(applicationService, never()).submit(any(), any());
    }
}
