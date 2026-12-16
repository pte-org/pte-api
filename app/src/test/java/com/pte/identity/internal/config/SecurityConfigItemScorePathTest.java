package com.pte.identity.internal.config;

import org.junit.jupiter.api.Test;
import org.springframework.util.AntPathMatcher;

import java.lang.reflect.Field;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The item rules in force are public for the "About PTE" page; versions, drafts and the vendor tools are not. */
class SecurityConfigItemScorePathTest {

    private static final AntPathMatcher MATCHER = new AntPathMatcher();
    private static final String BASE = "/api/v1/scoring-rubrics";

    @SuppressWarnings("unchecked")
    private static boolean isPublic(String path) throws Exception {
        Field field = SecurityConfig.class.getDeclaredField("PUBLIC_PATHS");
        field.setAccessible(true);
        return ((List<String>) field.get(null)).stream().anyMatch(pattern -> MATCHER.match(pattern, path));
    }

    @Test
    void onlyTheRulesAndSampleScoresOfTheActiveVersionArePublic() throws Exception {
        assertThat(isPublic(BASE + "/active/item-rules")).isTrue();
        assertThat(isPublic(BASE + "/active/item-scores")).isTrue();
        assertThat(isPublic(BASE + "/active")).isFalse();
        assertThat(isPublic(BASE + "/task-types")).isFalse();
        assertThat(isPublic(BASE + "/versions")).isFalse();
        assertThat(isPublic(BASE + "/simulations")).isFalse();
        assertThat(isPublic(BASE + "/item-formula/check")).isFalse();
    }
}
