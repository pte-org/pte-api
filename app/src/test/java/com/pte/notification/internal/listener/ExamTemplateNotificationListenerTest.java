package com.pte.notification.internal.listener;

import com.pte.assessment.dto.event.ExamTemplateActivatedEvent;
import com.pte.identity.IdentityRoleMember;
import com.pte.identity.IdentityService;
import com.pte.identity.domain.Role;
import com.pte.notification.InboxNotificationRequested;
import com.pte.notification.InboxRecipient;
import com.pte.notification.domain.enums.InboxNotificationType;
import com.pte.notification.domain.enums.InboxTargetType;
import com.pte.notification.internal.service.InboxAppendService;
import com.pte.tenancy.TenancyService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ExamTemplateNotificationListenerTest {

    private final IdentityService identityService = mock(IdentityService.class);
    private final TenancyService tenancyService = mock(TenancyService.class);
    private final InboxAppendService appender = mock(InboxAppendService.class);
    private final ExamTemplateNotificationListener listener =
            new ExamTemplateNotificationListener(identityService, tenancyService, appender);
    private final ExamTemplateActivatedEvent event =
            new ExamTemplateActivatedEvent(UUID.randomUUID(), "PTE 22 task type", 8, Instant.parse("2026-12-23T10:00:00Z"));

    @Test
    void tellsTheHostsOfActiveCentresOnly() {
        UUID host = UUID.randomUUID();
        UUID active = UUID.randomUUID();
        UUID suspended = UUID.randomUUID();
        when(identityService.findActiveRoleMembers(Role.HOST_ADMIN)).thenReturn(List.of(
                new IdentityRoleMember(host, active), new IdentityRoleMember(UUID.randomUUID(), suspended)));
        when(tenancyService.findActiveTenantIds(Set.of(active, suspended))).thenReturn(Set.of(active));

        listener.onActivated(event);

        ArgumentCaptor<InboxNotificationRequested> captor = ArgumentCaptor.forClass(InboxNotificationRequested.class);
        verify(appender).append(captor.capture());
        InboxNotificationRequested request = captor.getValue();
        assertThat(request.type()).isEqualTo(InboxNotificationType.EXAM_TEMPLATE_CHANGED);
        assertThat(request.targetType()).isEqualTo(InboxTargetType.EXAM_TEMPLATE);
        assertThat(request.targetPublicId()).isEqualTo(event.templatePublicId());
        assertThat(request.recipients()).containsExactly(new InboxRecipient(host, active));
        // The web client matches this sentence to translate it.
        assertThat(request.body()).isEqualTo("'PTE 22 task type' version 8 is now the default exam template. "
                + "New exams use it; exams already generated and your own templates do not change.");
    }

    @Test
    void doesNothingWithoutAnActiveHost() {
        when(identityService.findActiveRoleMembers(Role.HOST_ADMIN)).thenReturn(List.of());
        when(tenancyService.findActiveTenantIds(Set.of())).thenReturn(Set.of());

        listener.onActivated(event);

        verify(appender, never()).append(any());
    }
}
