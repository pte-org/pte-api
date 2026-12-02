package com.pte.billing.internal.controller;

import com.pte.billing.domain.enums.ApplicationQuestionType;
import com.pte.billing.internal.dto.response.PublicApplicationQuestionResponse;
import com.pte.billing.internal.exception.application.ApplicationAnswerInvalidException;
import com.pte.billing.internal.service.ApplicationQuestionService;
import com.pte.billing.internal.service.ApplicationSubmissionService;
import com.pte.billing.internal.service.TenantApplicationService;
import com.pte.shared.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The two public routes of the organization application: the questions it asks, and submitting it. */
@ExtendWith(MockitoExtension.class)
class TenantApplicationPublicEndpointsTest {

    private static final String BASIC = "\"orgName\":\"Acme School\",\"orgType\":\"SCHOOL\",\"requestedCode\":\"acme\","
            + "\"contactEmail\":\"contact@acme.example\",\"taxCode\":\"0123456789\"";
    private static final String LOCATION = "\"provinceCode\":\"1\",\"wardCode\":\"4\",\"address\":\"24 Hoàng Hữ Nam\"";
    private static final String APPLICATIONS = "/api/v1/applications";

    @Mock
    private TenantApplicationService applicationService;
    @Mock
    private ApplicationSubmissionService submissionService;
    @Mock
    private ApplicationQuestionService questionService;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders
                .standaloneSetup(new TenantApplicationController(applicationService, submissionService, questionService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private org.springframework.test.web.servlet.ResultActions submit(String body) throws Exception {
        return mvc.perform(post(APPLICATIONS).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void theActiveQuestionsAreServedWithWhatTheFormNeeds() throws Exception {
        UUID id = UUID.randomUUID();
        when(questionService.listActive()).thenReturn(List.of(new PublicApplicationQuestionResponse(id,
                "Thành lập năm nào?", "Founded?", ApplicationQuestionType.YEAR, null, null, true, List.of())));

        mvc.perform(get(APPLICATIONS + "/questions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].publicId").value(id.toString()))
                .andExpect(jsonPath("$.data[0].questionType").value("YEAR"))
                .andExpect(jsonPath("$.data[0].required").value(true))
                .andExpect(jsonPath("$.data[0].active").doesNotExist())
                .andExpect(jsonPath("$.data[0].sortOrder").doesNotExist());
    }

    @Test
    void anApplicationWithAnAddressAndAnswersGoesToTheSubmissionService() throws Exception {
        String answered = "{" + BASIC + "," + LOCATION + ",\"answers\":[{\"questionId\":\"" + UUID.randomUUID()
                + "\",\"answer\":\"2015\"}]}";

        submit(answered).andExpect(status().isOk());

        verify(submissionService).submit(any());
    }

    @Test
    void anApplicationWithoutAnyAnswersIsAcceptedWhenNoQuestionIsActive() throws Exception {
        submit("{" + BASIC + "," + LOCATION + "}").andExpect(status().isOk());

        verify(submissionService).submit(any());
    }

    @Test
    void theProvinceTheWardAndTheAddressAreRequired() throws Exception {
        for (String missing : List.of("provinceCode", "wardCode", "address")) {
            String location = LOCATION.replaceAll("\"" + missing + "\":\"[^\"]*\"", "\"" + missing + "\":\" \"");
            submit("{" + BASIC + "," + location + "}").andExpect(status().isBadRequest());
        }
        verify(submissionService, never()).submit(any());
    }

    @Test
    void theAddressIsLimitedToTwoHundredFiftyFiveCharacters() throws Exception {
        String longAddress = LOCATION.replace("24 Hoàng Hữ Nam", "a".repeat(256));

        submit("{" + BASIC + "," + longAddress + "}").andExpect(status().isBadRequest());
    }

    @Test
    void anAnswerNeedsItsQuestionAndIsLimitedInLength() throws Exception {
        String noQuestion = "{" + BASIC + "," + LOCATION + ",\"answers\":[{\"answer\":\"x\"}]}";
        String tooLong = "{" + BASIC + "," + LOCATION + ",\"answers\":[{\"questionId\":\"" + UUID.randomUUID()
                + "\",\"answer\":\"" + "a".repeat(2001) + "\"}]}";

        submit(noQuestion).andExpect(status().isBadRequest());
        submit(tooLong).andExpect(status().isBadRequest());
    }

    @Test
    void aRefusedAnswerIsReportedWithItsQuestionAndReason() throws Exception {
        UUID question = UUID.randomUUID();
        doThrow(new ApplicationAnswerInvalidException(question, "INVALID_YEAR")).when(submissionService).submit(any());

        submit("{" + BASIC + "," + LOCATION + "}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("APPLICATION_ANSWER_INVALID"))
                .andExpect(jsonPath("$.data.questionId").value(question.toString()))
                .andExpect(jsonPath("$.data.reason").value("INVALID_YEAR"));
    }
}
