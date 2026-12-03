package com.pte.billing.internal.controller;

import com.pte.billing.domain.enums.ApplicationQuestionType;
import com.pte.billing.internal.dto.response.ApplicationQuestionResponse;
import com.pte.billing.internal.exception.application.ApplicationQuestionInvalidException;
import com.pte.billing.internal.exception.application.ApplicationQuestionLimitException;
import com.pte.billing.internal.exception.application.ApplicationQuestionNotFoundException;
import com.pte.billing.internal.service.ApplicationQuestionService;
import com.pte.shared.exception.GlobalExceptionHandler;
import com.pte.shared.security.CurrentUser;
import com.pte.shared.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AdminApplicationQuestionControllerTest {

    private static final String BASE = "/api/v1/admin/application-questions";
    private static final String VALID_BODY = "{\"promptVi\":\"Thành lập năm nào?\",\"promptEn\":\"Founded?\","
            + "\"questionType\":\"YEAR\",\"minValue\":null,\"maxValue\":null,\"required\":true,\"active\":true}";

    @Mock
    private ApplicationQuestionService questionService;

    private final CurrentUser admin = new CurrentUser(UUID.randomUUID(), null, List.of("PLATFORM_ADMIN"));
    private MockedStatic<CurrentUserContext> context;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        context = Mockito.mockStatic(CurrentUserContext.class);
        context.when(CurrentUserContext::required).thenReturn(admin);
        mvc = MockMvcBuilders.standaloneSetup(new AdminApplicationQuestionController(questionService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @AfterEach
    void tearDown() {
        context.close();
    }

    private static ApplicationQuestionResponse response(UUID id) {
        return new ApplicationQuestionResponse(id, "vi", "en", ApplicationQuestionType.YEAR, null, null, true, true, 1,
                List.of());
    }

    @Test
    void onlyPlatformAdministratorsCanReachIt() {
        PreAuthorize rule = AdminApplicationQuestionController.class.getAnnotation(PreAuthorize.class);

        assertThat(rule).isNotNull();
        assertThat(rule.value()).isEqualTo("hasRole('PLATFORM_ADMIN')");
    }

    @Test
    void listsTheQuestions() throws Exception {
        UUID id = UUID.randomUUID();
        when(questionService.list()).thenReturn(List.of(response(id)));

        mvc.perform(get(BASE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].publicId").value(id.toString()))
                .andExpect(jsonPath("$.data[0].questionType").value("YEAR"));
    }

    @Test
    void createsAQuestionAsTheCaller() throws Exception {
        UUID id = UUID.randomUUID();
        when(questionService.create(any(), eq(admin))).thenReturn(response(id));

        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.publicId").value(id.toString()));
    }

    @Test
    void refusesAQuestionMissingEitherLanguage() throws Exception {
        String missingEnglish = "{\"promptVi\":\"Câu hỏi\",\"promptEn\":\"  \",\"questionType\":\"TEXT\","
                + "\"required\":true,\"active\":true}";

        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(missingEnglish))
                .andExpect(status().isBadRequest());
        verify(questionService, never()).create(any(), any());
    }

    @Test
    void refusesAQuestionWithoutAType() throws Exception {
        String noType = "{\"promptVi\":\"Câu hỏi\",\"promptEn\":\"Question\",\"required\":true,\"active\":true}";

        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(noType))
                .andExpect(status().isBadRequest());
    }

    @Test
    void refusesAPromptOverFiveHundredCharacters() throws Exception {
        String tooLong = "{\"promptVi\":\"" + "a".repeat(501) + "\",\"promptEn\":\"Question\","
                + "\"questionType\":\"TEXT\",\"required\":true,\"active\":true}";

        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(tooLong))
                .andExpect(status().isBadRequest());
    }

    private static String choiceBody(String options) {
        return "{\"promptVi\":\"Quy mô\",\"promptEn\":\"Scale\",\"questionType\":\"SINGLE_CHOICE\","
                + "\"required\":true,\"active\":true,\"options\":" + options + "}";
    }

    @Test
    void acceptsAChoiceQuestionWithOptionsInBothLanguages() throws Exception {
        when(questionService.create(any(), eq(admin))).thenReturn(response(UUID.randomUUID()));
        String options = "[{\"labelVi\":\"Nhỏ\",\"labelEn\":\"Small\"},{\"value\":\"big\",\"labelVi\":\"Lớn\",\"labelEn\":\"Large\"}]";

        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(choiceBody(options)))
                .andExpect(status().isOk());
    }

    @Test
    void refusesAnOptionWithoutBothLabels() throws Exception {
        String options = "[{\"labelVi\":\"Nhỏ\",\"labelEn\":\"  \"},{\"labelVi\":\"Lớn\",\"labelEn\":\"Large\"}]";

        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(choiceBody(options)))
                .andExpect(status().isBadRequest());
        verify(questionService, never()).create(any(), any());
    }

    @Test
    void refusesAnOptionLabelOverEightyCharactersAndABadValue() throws Exception {
        String longLabel = "[{\"labelVi\":\"" + "a".repeat(81) + "\",\"labelEn\":\"A\"},{\"labelVi\":\"B\",\"labelEn\":\"B\"}]";
        String badValue = "[{\"value\":\"bad value!\",\"labelVi\":\"A\",\"labelEn\":\"A\"},{\"labelVi\":\"B\",\"labelEn\":\"B\"}]";

        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(choiceBody(longLabel)))
                .andExpect(status().isBadRequest());
        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(choiceBody(badValue)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void refusesMoreThanTenOptions() throws Exception {
        StringBuilder options = new StringBuilder("[");
        for (int index = 0; index < 11; index++) {
            options.append(index == 0 ? "" : ",").append("{\"labelVi\":\"V").append(index)
                    .append("\",\"labelEn\":\"E").append(index).append("\"}");
        }
        options.append("]");

        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(choiceBody(options.toString())))
                .andExpect(status().isBadRequest());
    }

    @Test
    void reportsTheActiveLimitAsAConflictWithItsCode() throws Exception {
        when(questionService.create(any(), any())).thenThrow(new ApplicationQuestionLimitException());

        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("APPLICATION_QUESTION_LIMIT_REACHED"));
    }

    @Test
    void reportsABadRangeAsUnprocessable() throws Exception {
        when(questionService.create(any(), any())).thenThrow(new ApplicationQuestionInvalidException("bad range"));

        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("APPLICATION_QUESTION_INVALID"));
    }

    @Test
    void updatesAQuestionAndReportsAnUnknownOneAsNotFound() throws Exception {
        UUID id = UUID.randomUUID();
        UUID unknown = UUID.randomUUID();
        when(questionService.update(eq(id), any(), eq(admin))).thenReturn(response(id));
        when(questionService.update(eq(unknown), any(), any())).thenThrow(new ApplicationQuestionNotFoundException());

        mvc.perform(put(BASE + "/" + id).contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isOk());
        mvc.perform(put(BASE + "/" + unknown).contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("APPLICATION_QUESTION_NOT_FOUND"));
    }

    @Test
    void movesAQuestionAndReturnsTheWholeList() throws Exception {
        UUID id = UUID.randomUUID();
        when(questionService.move(eq(id), any(), eq(admin))).thenReturn(List.of(response(id)));

        mvc.perform(patch(BASE + "/" + id + "/position").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"direction\":\"UP\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].publicId").value(id.toString()));
    }

    @Test
    void refusesAMoveWithoutADirectionOrWithAnUnknownOne() throws Exception {
        UUID id = UUID.randomUUID();

        mvc.perform(patch(BASE + "/" + id + "/position").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch(BASE + "/" + id + "/position").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"direction\":\"SIDEWAYS\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void deletesAQuestion() throws Exception {
        UUID id = UUID.randomUUID();

        mvc.perform(delete(BASE + "/" + id)).andExpect(status().isOk());

        verify(questionService).delete(id, admin);
    }
}
