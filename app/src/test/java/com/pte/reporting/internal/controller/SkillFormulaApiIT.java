package com.pte.reporting.internal.controller;

import com.pte.reporting.internal.formula.version.SkillFormulaPostgresContext;
import com.pte.shared.exception.GlobalExceptionHandler;
import com.pte.shared.security.ResourceServerJwt;
import com.pte.shared.security.SecurityClaims;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** The whole life of a formula over HTTP, against the real services and a throwaway PostgreSQL. */
@Testcontainers(disabledWithoutDocker = true)
class SkillFormulaApiIT {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    private static final String BASE = "/api/v1/skill-score-formulas";
    private static final JsonMapper JSON = JsonMapper.builder().build();
    /** 200 x the weighted share of correct work. */
    private static final String DOUBLE_SHARE = """
            [{"type":"NUMBER","value":"200"},{"type":"OPERATOR","value":"*"},{"type":"GROUP","children":[
              {"type":"SUM","children":[{"type":"VARIABLE","value":"w"},{"type":"OPERATOR","value":"*"},
                {"type":"VARIABLE","value":"avg"},{"type":"OPERATOR","value":"/"},{"type":"NUMBER","value":"100"}]},
              {"type":"OPERATOR","value":"/"},
              {"type":"SUM","children":[{"type":"VARIABLE","value":"w"}]}]}]""";

    private static final String SHARE_OF_ONE_HUNDRED = "[{\"type\":\"NUMBER\",\"value\":\"100\"}]";
    private static final String NEW_DRAFT =
            "{\"name\":\" New scale \",\"rounding\":\"HALF_UP\",\"blocks\":" + SHARE_OF_ONE_HUNDRED + "}";

    private static AnnotationConfigApplicationContext context;
    private static MockMvc mvc;

    @BeforeAll
    static void start() {
        context = SkillFormulaPostgresContext.start(POSTGRES, SkillFormulaVersionController.class,
                ActiveSkillFormulaController.class);
        mvc = MockMvcBuilders.standaloneSetup(context.getBean(SkillFormulaVersionController.class),
                        context.getBean(ActiveSkillFormulaController.class))
                .setControllerAdvice(new GlobalExceptionHandler(), new SkillFormulaBodyLimitAdvice()).build();
    }

    @AfterAll
    static void stop() {
        if (context != null) {
            context.close();
        }
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void aFormulaGoesFromDraftToActiveAndThenScoresWhatAnyoneAsks() throws Exception {
        signIn("ACADEMIC_STAFF");
        JsonNode active = data(send(get(BASE + "/active"), 200));
        assertThat(active.get("expression").asString()).isEqualTo("10 + 80 * (SUM(w * avg / 100) / SUM(w))");
        assertThat(List.of(active.get("scaleMin").asInt(), active.get("scaleMax").asInt())).containsExactly(10, 90);

        JsonNode draft = data(send(post(BASE).content(NEW_DRAFT), 200));
        String id = draft.get("publicId").asString();
        assertThat(draft.get("status").asString()).isEqualTo("DRAFT");
        assertThat(draft.get("name").asString()).isEqualTo("New scale");
        assertThat(active.get("name")).isNull();

        JsonNode preview = data(send(post(BASE + "/preview")
                .content("{\"rounding\":\"HALF_UP\",\"blocks\":" + DOUBLE_SHARE + "}"), 200));
        assertThat(preview.get("valid").asBoolean()).isTrue();
        assertThat(preview.get("scaleMax").asInt()).isEqualTo(200);

        JsonNode saved = data(send(put(BASE + "/" + id).content("{\"name\":\"Double share\",\"rounding\":\"HALF_UP\",\"lockVersion\":"
                + draft.get("lockVersion").asLong() + ",\"blocks\":" + DOUBLE_SHARE + "}"), 200));
        assertThat(saved.get("expression").asString()).isEqualTo(preview.get("expression").asString());
        assertThat(saved.get("name").asString()).isEqualTo("Double share");

        JsonNode pending = data(send(patch(BASE + "/" + id + "/status").content("{\"target\":\"PENDING\"}"), 200));
        String activation = "{\"target\":\"ACTIVE\",\"lockVersion\":" + pending.get("lockVersion").asLong()
                + ",\"expectedActiveVersionPublicId\":\"" + activeId() + "\"}";
        send(patch(BASE + "/" + id + "/status").content(activation), 403);
        signIn("ACADEMIC_MANAGER");
        send(patch(BASE + "/" + id + "/status").content(activation), 200);

        assertThat(data(send(get(BASE + "?status=ACTIVE"), 200)).get(0).get("publicId").asString()).isEqualTo(id);
        assertThat(data(send(get(BASE + "?versionNo=1"), 200)).get(0).get("status").asString()).isEqualTo("RETIRED");
        SecurityContextHolder.clearContext();
        JsonNode scored = data(send(post(BASE + "/active/evaluate").content(evaluation()), 200));
        assertThat(scored.get("skills").get(0).get("score").asInt()).isEqualTo(100);
        assertThat(scored.get("skills").get(0).get("sums").get(0).get("values").size()).isOne();
        assertThat(scored.get("overall").get("score").asInt()).isEqualTo(100);
        assertThat(scored.get("overall").get("scaleMax").asInt()).isEqualTo(200);
    }

    @Test
    void aDraftCanBeDiscardedOverHttp() throws Exception {
        signIn("ACADEMIC_STAFF");
        String id = data(send(post(BASE).content(NEW_DRAFT), 200)).get("publicId").asString();

        send(delete(BASE + "/" + id), 200);

        send(get(BASE + "/" + id), 404);
        send(delete(BASE + "/" + activeId()), 409);
    }

    @Test
    void brokenRequestsAreRefusedAndNothingIsSaved() throws Exception {
        signIn("ACADEMIC_STAFF");
        JsonNode draft = data(send(post(BASE).content(NEW_DRAFT), 200));
        String id = draft.get("publicId").asString();
        long lock = draft.get("lockVersion").asLong();
        String outsideSum = "[{\"type\":\"VARIABLE\",\"value\":\"avg\"}]";

        JsonNode refused = body(send(put(BASE + "/" + id).content(
                "{\"name\":\"N\",\"rounding\":\"HALF_UP\",\"lockVersion\":" + lock + ",\"blocks\":" + outsideSum
                        + "}"), 400));
        assertThat(refused.get("code").asString()).isEqualTo("SKILL_FORMULA_INVALID");
        assertThat(refused.get("data").get(0).get("blockPath").asString()).isEqualTo("0");

        JsonNode preview = data(send(post(BASE + "/preview")
                .content("{\"rounding\":\"HALF_UP\",\"blocks\":" + outsideSum + "}"), 200));
        assertThat(preview.get("valid").asBoolean()).isFalse();
        assertThat(preview.get("errors").get(0).get("code").asString()).isEqualTo("FORMULA_VARIABLE_OUTSIDE_SUM");

        send(put(BASE + "/" + id).content("{\"rounding\":\"UP\",\"lockVersion\":0,\"blocks\":[]}"), 400);
        send(put(BASE + "/" + id).content("{\"blocks\":[]}"), 400);
        send(put(BASE + "/" + id).content("{\"name\":\"N\",\"rounding\":\"HALF_UP\",\"lockVersion\":" + (lock + 7)
                + ",\"blocks\":" + DOUBLE_SHARE + "}"), 409);
        // A name is required and short enough, and a formula is saved only when it is valid.
        for (String name : List.of("  ", "x".repeat(151))) {
            send(post(BASE).content("{\"name\":\"" + name + "\",\"rounding\":\"HALF_UP\",\"blocks\":"
                    + SHARE_OF_ONE_HUNDRED + "}"), 400);
        }
        send(post(BASE).content("{\"name\":\"N\",\"rounding\":\"HALF_UP\",\"blocks\":" + outsideSum + "}"), 400);
        send(patch(BASE + "/" + id + "/status").content("{\"target\":\"RETIRED\"}"), 409);
        send(patch(BASE + "/" + id + "/status").content("{}"), 400);
        assertThat(data(send(get(BASE + "/" + id), 200)).get("lockVersion").asLong()).isEqualTo(lock);
    }

    private static String activeId() throws Exception {
        return data(send(get(BASE + "?status=ACTIVE"), 200)).get(0).get("publicId").asString();
    }

    /** Four skills, each with one task type answered at half marks. */
    private static String evaluation() {
        return Stream.of("SPEAKING", "WRITING", "READING", "LISTENING")
                .map(skill -> "{\"skill\":\"" + skill
                        + "\",\"terms\":[{\"taskType\":\"READ_ALOUD\",\"weight\":14,\"average\":50},"
                        + "{\"taskType\":\"IGNORED\",\"weight\":0,\"average\":10}]}")
                .collect(Collectors.joining(",", "{\"skills\":[", "]}"));
    }

    private static ResultActions send(MockHttpServletRequestBuilder request, int status) throws Exception {
        ResultActions result = mvc.perform(request.contentType("application/json"));
        assertThat(result.andReturn().getResponse().getStatus())
                .as(result.andReturn().getResponse().getContentAsString()).isEqualTo(status);
        return result;
    }

    private static JsonNode body(ResultActions result) throws Exception {
        return JSON.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private static JsonNode data(ResultActions result) throws Exception {
        return body(result).get("data");
    }

    private static void signIn(String role) {
        Jwt jwt = Jwt.withTokenValue("test").header("alg", "RS256").subject(UUID.randomUUID().toString())
                .claim(SecurityClaims.ROLES, List.of(role)).build();
        SecurityContextHolder.getContext().setAuthentication(ResourceServerJwt.rolesConverter().convert(jwt));
    }
}
