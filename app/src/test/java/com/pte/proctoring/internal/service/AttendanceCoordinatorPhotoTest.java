package com.pte.proctoring.internal.service;

import com.pte.attempt.AttemptService;
import com.pte.identity.IdentityService;
import com.pte.identity.StudentPhotoLookupService;
import com.pte.media.dto.response.StudentPhotoUrls;
import com.pte.session.SessionService;
import com.pte.session.domain.enums.AttendanceStatus;
import com.pte.session.dto.response.AttendancePageView;
import com.pte.session.dto.response.AttendanceRowView;
import com.pte.session.dto.response.AttendanceSummaryView;
import com.pte.shared.security.CurrentUser;
import com.pte.shared.web.PageMeta;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The proctor roster carries each student's reference photo links, resolved once per page. */
class AttendanceCoordinatorPhotoTest {

    private final SessionService sessionService = mock(SessionService.class);
    private final AttemptService attemptService = mock(AttemptService.class);
    private final StudentPhotoLookupService photos = mock(StudentPhotoLookupService.class);
    private final AttendanceCoordinatorService service = new AttendanceCoordinatorService(
            sessionService, attemptService, mock(IdentityService.class), photos);

    private final UUID sessionId = UUID.randomUUID();
    private final UUID tenantId = UUID.randomUUID();
    private final CurrentUser proctor = new CurrentUser(UUID.randomUUID(), tenantId, List.of("PROCTOR"));

    private static AttendanceRowView row(UUID student) {
        return new AttendanceRowView(student, UUID.randomUUID(), "Name", "a@b.c", AttendanceStatus.UNMARKED, 0L,
                null, null, null, null, true, null, null, null, null, "UNVERIFIED", null, null, null);
    }

    private void page(AttendanceRowView... rows) {
        when(sessionService.getAttendanceRoster(any(), any(), any(), org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.anyInt(), any(), org.mockito.ArgumentMatchers.anyBoolean()))
                .thenReturn(new AttendancePageView(sessionId, List.of(rows),
                        new PageMeta(0, 20, rows.length, 1, true, true, false, false),
                        new AttendanceSummaryView(rows.length, rows.length, 0, 0, 0), true, null, null, null, null,
                        null));
    }

    @Test
    void everyRowGetsItsStudentsPhotoAndAStudentWithoutOneGetsNulls() {
        UUID withPhoto = UUID.randomUUID();
        UUID legacy = UUID.randomUUID();
        page(row(withPhoto), row(legacy));
        when(photos.findPhotoUrls(eq(tenantId), any()))
                .thenReturn(Map.of(withPhoto, new StudentPhotoUrls("https://cdn/thumb.jpg", "https://cdn/big.jpg")));

        List<AttendanceRowView> rows = service.getAttendanceRoster(sessionId, null, null, 0, 20, proctor, false).data();

        assertThat(rows.get(0).photoThumbnailUrl()).isEqualTo("https://cdn/thumb.jpg");
        assertThat(rows.get(0).photoUrl()).isEqualTo("https://cdn/big.jpg");
        assertThat(rows.get(1).photoThumbnailUrl()).isNull();
        assertThat(rows.get(1).photoUrl()).isNull();
        verify(photos, times(1)).findPhotoUrls(eq(tenantId), any());
    }

    @Test
    void aPhotoLookupFailureStillReturnsTheRoster() {
        UUID student = UUID.randomUUID();
        page(row(student));
        when(photos.findPhotoUrls(any(), any())).thenThrow(new IllegalStateException("cloudinary down"));

        List<AttendanceRowView> rows = service.getAttendanceRoster(sessionId, null, null, 0, 20, proctor, false).data();

        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).photoUrl()).isNull();
    }
}
