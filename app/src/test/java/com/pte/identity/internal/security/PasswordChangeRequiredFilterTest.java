package com.pte.identity.internal.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * FR-07: a non-student account whose token carries {@code pwd_change_required} may only change its password or log
 * out; every other API answers 403 PASSWORD_CHANGE_REQUIRED in the standard error envelope.
 */
class PasswordChangeRequiredFilterTest {

    private static final String CLAIM = "pwd_change_required";
    private final PasswordChangeRequiredFilter filter = new PasswordChangeRequiredFilter(JsonMapper.builder().build());

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private void authenticate(Boolean claim) {
        Jwt.Builder jwt = Jwt.withTokenValue("t").header("alg", "RS256").subject("u-1")
                .claim("roles", List.of("HOST_ADMIN"));
        if (claim != null) {
            jwt.claim(CLAIM, claim);
        }
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt.build()));
    }

    private MockHttpServletResponse call(String method, String uri, MockFilterChain chain) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, uri);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, chain);
        return response;
    }

    @Test
    void flaggedToken_isBlockedOnOtherApis() throws Exception {
        authenticate(true);
        MockFilterChain chain = new MockFilterChain();

        MockHttpServletResponse response = call("GET", "/api/v1/exam-definitions", chain);

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentAsString()).contains("PASSWORD_CHANGE_REQUIRED");
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    void flaggedToken_canChangePassword() throws Exception {
        authenticate(true);
        MockFilterChain chain = new MockFilterChain();

        MockHttpServletResponse response = call("POST", "/api/v1/auth/change-password", chain);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void flaggedToken_canLogout() throws Exception {
        authenticate(true);
        MockFilterChain chain = new MockFilterChain();

        call("POST", "/api/v1/auth/logout", chain);

        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void tokenWithoutTheClaim_passesEverywhere() throws Exception {
        authenticate(null);
        MockFilterChain chain = new MockFilterChain();

        MockHttpServletResponse response = call("GET", "/api/v1/exam-definitions", chain);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void claimSetToFalse_passes() throws Exception {
        authenticate(false);
        MockFilterChain chain = new MockFilterChain();

        call("GET", "/api/v1/exam-definitions", chain);

        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void unauthenticatedRequest_isLeftToTheRestOfTheChain() throws Exception {
        MockFilterChain chain = new MockFilterChain();

        MockHttpServletResponse response = call("POST", "/api/v1/auth/login", chain);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(chain.getRequest()).isNotNull();
    }
}
