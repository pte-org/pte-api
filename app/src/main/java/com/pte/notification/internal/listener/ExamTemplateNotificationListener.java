package com.pte.notification.internal.listener;

import com.pte.assessment.dto.event.ExamTemplateActivatedEvent;
import com.pte.identity.IdentityRoleMember;
import com.pte.identity.IdentityService;
import com.pte.identity.domain.Role;
import com.pte.notification.InboxNotificationRequested;
import com.pte.notification.InboxRecipient;
import com.pte.notification.domain.enums.InboxCategory;
import com.pte.notification.domain.enums.InboxImportance;
import com.pte.notification.domain.enums.InboxNotificationType;
import com.pte.notification.domain.enums.InboxTargetType;
import com.pte.notification.internal.constant.InboxConstants;
import com.pte.notification.internal.service.InboxAppendService;
import com.pte.tenancy.TenancyService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Tells the hosts of every active centre that the platform's default exam template is another version now. */
@Component
public class ExamTemplateNotificationListener {

    private final IdentityService identityService;
    private final TenancyService tenancyService;
    private final InboxAppendService appender;

    public ExamTemplateNotificationListener(IdentityService identityService, TenancyService tenancyService,
            InboxAppendService appender) {
        this.identityService = identityService;
        this.tenancyService = tenancyService;
        this.appender = appender;
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT, fallbackExecution = false)
    public void onActivated(ExamTemplateActivatedEvent event) {
        List<InboxRecipient> recipients = activeHosts();
        if (recipients.isEmpty()) {
            return;
        }
        // A retired version can be activated again, so the time is part of the key.
        String eventKey = "exam-template:%s:activated:%d".formatted(event.templatePublicId(),
                event.occurredAt().toEpochMilli());
        appender.append(new InboxNotificationRequested(
                InboxConstants.SCHEMA_VERSION,
                eventKey,
                InboxNotificationType.EXAM_TEMPLATE_CHANGED,
                InboxCategory.SYSTEM_NOTICE,
                InboxImportance.INFO,
                InboxConstants.EXAM_TEMPLATE_CHANGED_NOTIFICATION_TITLE,
                InboxConstants.EXAM_TEMPLATE_CHANGED_NOTIFICATION_BODY.formatted(event.name(), event.version()),
                InboxTargetType.EXAM_TEMPLATE,
                event.templatePublicId(),
                recipients));
    }

    private List<InboxRecipient> activeHosts() {
        List<IdentityRoleMember> hosts = identityService.findActiveRoleMembers(Role.HOST_ADMIN).stream()
                .filter(member -> member.userPublicId() != null && member.tenantId() != null)
                .toList();
        Set<UUID> activeTenants = tenancyService.findActiveTenantIds(
                hosts.stream().map(IdentityRoleMember::tenantId).collect(Collectors.toSet()));
        return hosts.stream()
                .filter(member -> activeTenants.contains(member.tenantId()))
                .map(member -> new InboxRecipient(member.userPublicId(), member.tenantId()))
                .toList();
    }
}
