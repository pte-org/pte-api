package com.pte.session.internal.service.attendance;

import com.pte.session.domain.ExamSession;
import com.pte.session.internal.exception.staff.ProctorNotAssignedException;
import com.pte.session.internal.repository.ExamSessionProctorRepository;
import com.pte.session.internal.repository.ExamSessionRepository;
import com.pte.shared.security.CurrentUser;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** The roster, which now exposes student photos, is only served to the host and to proctors of that very session. */
class AttendanceQueryServiceAccessTest {

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final ExamSessionRepository sessions = mock(ExamSessionRepository.class);
    private final ExamSessionProctorRepository proctors = mock(ExamSessionProctorRepository.class);
    private final AttendanceQueryService service =
            new AttendanceQueryService(jdbc, sessions, proctors, Clock.systemUTC());

    @Test
    void aProctorOfAnotherSessionGetsNoRosterAndNothingIsQueried() {
        UUID sessionId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        CurrentUser stranger = new CurrentUser(UUID.randomUUID(), tenantId, List.of("PROCTOR"));
        when(sessions.findByPublicIdAndTenantId(sessionId, tenantId)).thenReturn(Optional.of(new ExamSession()));
        when(proctors.isProctorAssigned(sessionId, stranger.userId(), tenantId)).thenReturn(false);

        assertThatThrownBy(() -> service.getRosterPage(sessionId, tenantId, null, null, 0, 20, stranger, false))
                .isInstanceOf(ProctorNotAssignedException.class);
        verifyNoInteractions(jdbc);
    }
}
