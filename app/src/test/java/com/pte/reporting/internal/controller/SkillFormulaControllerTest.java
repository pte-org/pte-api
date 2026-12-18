package com.pte.reporting.internal.controller;

import com.pte.reporting.internal.formula.FormulaConstants;
import com.pte.reporting.internal.formula.version.SkillFormulaApprovalService;
import com.pte.reporting.internal.formula.version.SkillFormulaCalculationService;
import com.pte.reporting.internal.formula.version.SkillFormulaDraftService;
import com.pte.reporting.internal.formula.version.SkillFormulaQueryService;
import com.pte.reporting.internal.formula.version.SkillFormulaResponseMapper;
import com.pte.shared.exception.GlobalExceptionHandler;
import com.pte.shared.security.ResourceServerJwt;
import com.pte.shared.security.SecurityClaims;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Who may call what, and what never reaches the services. The behaviour itself is covered by SkillFormulaApiIT. */
class SkillFormulaControllerTest {

    @Configuration
    @EnableMethodSecurity
    static class Security {
    }

    private static final String BASE = "/api/v1/skill-score-formulas";
    private static final String TERM = "{\"taskType\":\"A\",\"weight\":%s,\"average\":%s}";

    private final SkillFormulaQueryService queries = mock(SkillFormulaQueryService.class);
    private final SkillFormulaDraftService drafts = mock(SkillFormulaDraftService.class);
    private final SkillFormulaApprovalService approvals = mock(SkillFormulaApprovalService.class);
    private final SkillFormulaCalculationService calculations = mock(SkillFormulaCalculationService.class);
    private final SkillFormulaResponseMapper mapper = mock(SkillFormulaResponseMapper.class);
    private final String id = UUID.randomUUID().toString();
    private AnnotationConfigApplicationContext context;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        context = new AnnotationConfigApplicationContext();
        context.register(Security.class);
        context.registerBean(SkillFormulaVersionController.class, () ->
                new SkillFormulaVersionController(queries, drafts, approvals, calculations, mapper));
        context.refresh();
        mvc = MockMvcBuilders.standaloneSetup(context.getBean(SkillFormulaVersionController.class),
                        new ActiveSkillFormulaController(queries, calculations))
                .setControllerAdvice(new GlobalExceptionHandler(), new SkillFormulaBodyLimitAdvice()).build();
    }

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        context.close();
    }

    @ParameterizedTest
    @ValueSource(strings = {"HOST_ADMIN", "EXAMINER", "STUDENT", "PROCTOR", "PLATFORM_MANAGER"})
    void nonAcademicRolesCannotUseTheAdminApi(String role) throws Exception {
        signIn(role);
        String json = "application/json";

        mvc.perform(get(BASE)).andExpect(status().isForbidden());
        mvc.perform(get(BASE + "/" + id)).andExpect(status().isForbidden());
        mvc.perform(post(BASE).contentType(json).content("{\"name\":\"N\",\"blocks\":[],\"rounding\":\"HALF_DOWN\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(put(BASE + "/" + id).contentType(json)
                .content("{\"name\":\"N\",\"blocks\":[],\"rounding\":\"HALF_DOWN\",\"lockVersion\":0}")).andExpect(status().isForbidden());
        mvc.perform(delete(BASE + "/" + id)).andExpect(status().isForbidden());
        mvc.perform(patch(BASE + "/" + id + "/status").contentType(json).content("{\"target\":\"ACTIVE\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post(BASE + "/preview").contentType(json).content("{\"rounding\":\"HALF_DOWN\"}"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(queries, drafts, approvals, calculations);
    }

    @ParameterizedTest
    @ValueSource(strings = {"HALF_EVEN", "FLOOR", "CEILING"})
    void aDroppedRoundingIsRefusedBeforeItReachesTheServices(String rounding) throws Exception {
        signIn("ACADEMIC_STAFF");

        mvc.perform(post(BASE + "/preview").contentType("application/json")
                .content("{\"blocks\":[],\"rounding\":\"" + rounding + "\"}")).andExpect(status().isBadRequest());

        verifyNoInteractions(calculations);
    }

    @Test
    void anOversizedBodyIsRefusedBeforeItIsParsed() throws Exception {
        String padding = " ".repeat(FormulaConstants.MAX_REQUEST_BYTES);

        mvc.perform(post(BASE + "/active/evaluate").contentType("application/json")
                .content("{\"skills\":[]" + padding + "}")).andExpect(status().isPayloadTooLarge());

        verifyNoInteractions(calculations);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "14|101", "14|-1", "101|50", "1e-1000000000|50", "14|1e999999999", "null|50"})
    void outOfRangeNumbersNeverReachTheEvaluator(String weightAndAverage) throws Exception {
        String[] values = weightAndAverage.split("\\|");

        mvc.perform(post(BASE + "/active/evaluate").contentType("application/json")
                        .content(evaluation(4, TERM.formatted(values[0], values[1]))))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(calculations);
    }

    @Test
    void anEvaluationNeedsExactlyFourSkills() throws Exception {
        mvc.perform(post(BASE + "/active/evaluate").contentType("application/json")
                .content(evaluation(3, TERM.formatted(1, 50)))).andExpect(status().isBadRequest());
        mvc.perform(post(BASE + "/active/evaluate").contentType("application/json")
                .content(evaluation(4, TERM.formatted(1, "66.66666666666667")))).andExpect(status().isOk());
    }

    private static String evaluation(int skills, String term) {
        String skill = "{\"skill\":\"S\",\"terms\":[" + term + "]}";
        return "{\"skills\":[" + String.join(",", Collections.nCopies(skills, skill)) + "]}";
    }

    private static void signIn(String role) {
        Jwt jwt = Jwt.withTokenValue("test").header("alg", "RS256").subject(UUID.randomUUID().toString())
                .claim(SecurityClaims.ROLES, List.of(role)).build();
        SecurityContextHolder.getContext().setAuthentication(ResourceServerJwt.rolesConverter().convert(jwt));
    }
}
