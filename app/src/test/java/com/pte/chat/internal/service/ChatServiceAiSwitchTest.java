package com.pte.chat.internal.service;

import com.pte.chat.internal.client.ChatAiAnswer;
import com.pte.chat.internal.client.ChatAiUsage;
import com.pte.chat.internal.client.GeminiChatClient;
import com.pte.chat.internal.config.ChatAiProperties;
import com.pte.chat.internal.prompt.ChatPromptTexts;
import com.pte.chat.internal.service.quota.ChatQuotaService;
import com.pte.chat.internal.service.quota.ChatQuotaSnapshot;
import com.pte.chat.internal.service.quota.ChatQuotaTicket;
import com.pte.chat.internal.service.session.ChatConcurrencyGate;
import com.pte.chat.internal.service.session.ChatConcurrencyGate.Lease;
import com.pte.chat.internal.service.usage.ChatUsageRecorder;
import com.pte.practice.PracticeEntitlementGate;
import com.pte.shared.ai.AiCapability;
import com.pte.shared.ai.AiCapabilityGate;
import com.pte.shared.exception.DomainException;
import com.pte.shared.security.CurrentUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** FR-10: a switched-off chat answers AI_CHAT_DISABLED, never charges the daily quota and never calls the provider. */
class ChatServiceAiSwitchTest {

    private static final UUID STUDENT = UUID.randomUUID();

    private final CurrentUser caller = new CurrentUser(STUDENT, UUID.randomUUID(), List.of("STUDENT"));
    private final PracticeEntitlementGate entitlement = mock(PracticeEntitlementGate.class);
    private final ChatQuotaService quota = mock(ChatQuotaService.class);
    private final ChatConcurrencyGate concurrency = mock(ChatConcurrencyGate.class);
    private final GeminiChatClient client = mock(GeminiChatClient.class);
    private final ChatUsageRecorder usage = mock(ChatUsageRecorder.class);
    private final AiCapabilityGate gate = mock(AiCapabilityGate.class);
    private final Lease studentLease = mock(Lease.class);
    private final Lease slotLease = mock(Lease.class);
    private ChatService service;

    @BeforeEach
    void setUp() {
        ChatAiProperties properties = new ChatAiProperties();
        properties.setModel("gemini-2.5-flash-lite");
        properties.setMaxInputChars(1000);
        properties.setHistorySize(6);
        when(concurrency.lockStudent(STUDENT)).thenReturn(studentLease);
        when(concurrency.acquireSlot()).thenReturn(slotLease);
        when(quota.consume(STUDENT)).thenReturn(new ChatQuotaTicket(STUDENT, LocalDate.of(2026, 11, 28)));
        when(quota.snapshot(any(ChatQuotaTicket.class)))
                .thenReturn(new ChatQuotaSnapshot(1, 19, 20, Instant.parse("2026-11-28T17:00:00Z"), false));
        when(client.generate(any(), any(), any())).thenReturn(
                new ChatAiAnswer(true, "ok", new ChatAiUsage(1, 2, 3, "STOP"), "m"));
        service = new ChatService(entitlement, properties, quota, concurrency, client, usage,
                mock(ChatObservability.class), ChatPromptTexts.builtIn(), gate);
    }

    @Test
    void aSwitchedOffChatAnswersItsOwnCodeAndChargesNothing() {
        when(gate.isEnabled(AiCapability.CHAT)).thenReturn(false);

        assertThatThrownBy(() -> service.send(caller, new ChatSendCommand("Explain present perfect", null, "en")))
                .isInstanceOfSatisfying(DomainException.class, ex -> {
                    assertThat(ex.getCode()).isEqualTo("AI_CHAT_DISABLED");
                    assertThat(ex.getStatus()).isIn(HttpStatus.SERVICE_UNAVAILABLE, HttpStatus.CONFLICT);
                });

        verify(quota, never()).consume(any());
        verify(quota, never()).refundQuietly(any());
        verifyNoInteractions(client, usage);
    }

    @Test
    void aSwitchedOnChatStillChargesAndAnswers() {
        when(gate.isEnabled(AiCapability.CHAT)).thenReturn(true);

        ChatReply reply = service.send(caller, new ChatSendCommand("Explain present perfect", null, "en"));

        assertThat(reply.markdown()).isEqualTo("ok");
        verify(quota).consume(STUDENT);
    }
}
