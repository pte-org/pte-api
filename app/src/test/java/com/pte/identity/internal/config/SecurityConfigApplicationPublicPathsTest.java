package com.pte.identity.internal.config;

import org.junit.jupiter.api.Test;
import org.springframework.util.AntPathMatcher;

import java.lang.reflect.Field;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The public organization application form needs its questions and the province and ward lists before anyone can
 * sign in. Exactly those read-only paths are open; the admin side and the sign-in-only location catalog are not.
 */
class SecurityConfigApplicationPublicPathsTest {

    private static final AntPathMatcher MATCHER = new AntPathMatcher();

    @SuppressWarnings("unchecked")
    private static List<String> publicPaths() throws Exception {
        Field field = SecurityConfig.class.getDeclaredField("PUBLIC_PATHS");
        field.setAccessible(true);
        return (List<String>) field.get(null);
    }

    private static boolean isPublic(String path) throws Exception {
        return publicPaths().stream().anyMatch(pattern -> MATCHER.match(pattern, path));
    }

    @Test
    void theQuestionsAndTheLocationCatalogAreReachableWithoutSigningIn() throws Exception {
        assertThat(isPublic("/api/v1/applications/questions")).isTrue();
        assertThat(isPublic("/api/v1/public/locations/vietnam/provinces")).isTrue();
        assertThat(isPublic("/api/v1/public/locations/vietnam/provinces/1/wards")).isTrue();
    }

    @Test
    void nothingElseUnderThoseRootsIsOpened() throws Exception {
        assertThat(isPublic("/api/v1/applications/questions/extra")).isFalse();
        assertThat(isPublic("/api/v1/public/locations/vietnam")).isFalse();
        assertThat(isPublic("/api/v1/public/locations/vietnam/provinces/1/wards/2")).isFalse();
        assertThat(isPublic("/api/v1/public/locations/other/provinces")).isFalse();
    }

    @Test
    void theAdminQuestionsAndTheHostLocationCatalogStayBehindSignIn() throws Exception {
        assertThat(isPublic("/api/v1/admin/application-questions")).isFalse();
        assertThat(isPublic("/api/v1/admin/application-questions/abc")).isFalse();
        assertThat(isPublic("/api/v1/locations/vietnam/provinces")).isFalse();
    }
}
