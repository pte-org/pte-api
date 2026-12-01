package com.pte.chat.internal.service;

import com.pte.chat.internal.prompt.ChatPromptTexts;
import com.pte.chat.internal.client.OpenAiChatClient;
import com.pte.chat.internal.config.ChatAiProperties;
import com.pte.chat.internal.service.quota.ChatQuotaRepository;
import com.pte.chat.internal.service.quota.ChatQuotaService;
import com.pte.chat.internal.service.session.ChatConcurrencyGate;
import com.pte.chat.internal.service.usage.ChatUsageDailyRepository;
import com.pte.chat.internal.service.usage.ChatUsageRecorder;
import com.pte.chat.support.ChatTestData;
import com.pte.chat.support.FakeChatProviderServer;
import com.pte.shared.ai.AiCapabilityGate;
import com.pte.chat.support.MutableClock;
import com.pte.shared.security.CurrentUser;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;

/**
 * The real chat stack on a real Postgres with only the provider faked: real SQL, the real
 * {@link OpenAiChatClient} talking to a loopback {@link FakeChatProviderServer}. Built by hand (not by Spring) so each
 * test can pick its own limit, slot count, timeout and clock.
 */
final class ChatFlowHarness implements AutoCloseable {

    static final String MODEL = "Capstone";
    /** 2026-10-28 15:00 in Vietnam. */
    static final Instant START = Instant.parse("2026-10-28T08:00:00Z");
    static final LocalDate DAY = LocalDate.of(2026, 10, 28);

    final FakeChatProviderServer server;
    final MutableClock clock = new MutableClock(START);
    final ChatAiProperties properties = new ChatAiProperties();
    final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    final ChatTestData data;
    final ChatQuotaService quota;
    final ChatService service;

    ChatFlowHarness(NamedParameterJdbcTemplate jdbc, Consumer<ChatAiProperties> tuning, Duration providerTimeout)
            throws IOException {
        server = FakeChatProviderServer.start();
        properties.setEnabled(true);
        properties.setApiKey("gateway-dummy-key_1");
        properties.setModel(MODEL);
        tuning.accept(properties);
        data = new ChatTestData(jdbc);
        ChatObservability observability = new ChatObservability(meters);
        OpenAiChatClient client = new OpenAiChatClient(
                HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build(),
                JsonMapper.builder().build(), server.baseUri(), properties.getApiKey(), properties.getModel(),
                properties.getTemperature(), properties.getMaxTokens(), providerTimeout);
        quota = new ChatQuotaService(new ChatQuotaRepository(jdbc), properties, clock, observability);
        ChatUsageRecorder recorder = new ChatUsageRecorder(new ChatUsageDailyRepository(jdbc), properties, clock,
                observability);
        AiCapabilityGate aiGate = mock(AiCapabilityGate.class);
        when(aiGate.isEnabled(any())).thenReturn(true);
        service = new ChatService((caller, organization) -> { }, properties, quota,
                new ChatConcurrencyGate(properties, observability), client, recorder, observability,
                ChatPromptTexts.builtIn(), aiGate);
    }

    /** A harness whose entitlement gate lets everyone in. */
    static ChatFlowHarness open(NamedParameterJdbcTemplate jdbc, Consumer<ChatAiProperties> tuning)
            throws IOException {
        return new ChatFlowHarness(jdbc, tuning, Duration.ofSeconds(5));
    }

    static CurrentUser student(UUID id) {
        return new CurrentUser(id, UUID.randomUUID(), List.of("STUDENT"));
    }

    ChatReply send(UUID student, String message) {
        return service.send(student(student), new ChatSendCommand(message, null, "en"));
    }

    ChatReply send(CurrentUser caller, String message) {
        return service.send(caller, new ChatSendCommand(message, null, "en"));
    }

    /** Waits until the fake provider has received {@code count} requests (the call is then in flight). */
    void awaitProviderRequests(int count) throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        while (server.requestCount() < count) {
            if (System.nanoTime() > deadline) {
                throw new IllegalStateException("provider never received request " + count);
            }
            Thread.sleep(10);
        }
    }

    int used(UUID student) {
        return data.used(student, DAY);
    }

    @Override
    public void close() {
        server.close();
    }
}
