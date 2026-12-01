package com.pte.billing.internal.controller;

import com.pte.billing.internal.dto.response.AiCapabilitiesResponse;
import com.pte.shared.ai.AiCapability;
import com.pte.shared.ai.AiCapabilityGate;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AiCapabilityControllerTest {

    @Test
    void reportsEachSwitchAsTheGateSeesIt() {
        AiCapabilityGate gate = mock(AiCapabilityGate.class);
        when(gate.isEnabled(AiCapability.QUESTION_GENERATION)).thenReturn(true);
        when(gate.isEnabled(AiCapability.EXAM_SCORING)).thenReturn(false);
        when(gate.isEnabled(AiCapability.PRACTICE_SCORING)).thenReturn(true);
        when(gate.isEnabled(AiCapability.CHAT)).thenReturn(false);

        AiCapabilitiesResponse response = new AiCapabilityController(gate).capabilities().data();

        assertThat(response).isEqualTo(new AiCapabilitiesResponse(true, false, true, false));
    }
}
