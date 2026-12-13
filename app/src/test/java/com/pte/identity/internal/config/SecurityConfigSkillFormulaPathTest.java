package com.pte.identity.internal.config;

import org.junit.jupiter.api.Test;
import org.springframework.util.AntPathMatcher;

import java.lang.reflect.Field;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The formula in force is public for the "About PTE" page; everything that writes or lists versions is not. */
class SecurityConfigSkillFormulaPathTest {

    private static final AntPathMatcher MATCHER = new AntPathMatcher();
    private static final String BASE = "/api/v1/skill-score-formulas";

    @SuppressWarnings("unchecked")
    private static boolean isPublic(String path) throws Exception {
        Field field = SecurityConfig.class.getDeclaredField("PUBLIC_PATHS");
        field.setAccessible(true);
        return ((List<String>) field.get(null)).stream().anyMatch(pattern -> MATCHER.match(pattern, path));
    }

    @Test
    void onlyTheActiveFormulaAndItsEvaluationArePublic() throws Exception {
        assertThat(isPublic(BASE + "/active")).isTrue();
        assertThat(isPublic(BASE + "/active/evaluate")).isTrue();
        assertThat(isPublic(BASE)).isFalse();
        assertThat(isPublic(BASE + "/preview")).isFalse();
        assertThat(isPublic(BASE + "/8a0d4c1e-5b2f-4e7a-9c3d-000000000001")).isFalse();
        assertThat(isPublic(BASE + "/8a0d4c1e-5b2f-4e7a-9c3d-000000000001/status")).isFalse();
    }
}
