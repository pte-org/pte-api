package com.pte.identity.internal.security;

import com.pte.identity.internal.constant.IdentityConstants;
import com.pte.shared.web.ApiResponse;
import com.pte.shared.security.SecurityClaims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.HashSet;
import java.util.Set;

/**
 * FR-07: Blocks access to all endpoints except password change and logout when the JWT
 * claim {@code pwd_change_required} is present and true. Unauthenticated requests pass through.
 */
public class PasswordChangeRequiredFilter extends OncePerRequestFilter {

    private static final String CHANGE_PASSWORD_PATH = "/api/v1/auth/change-password";
    private static final String LOGOUT_PATH = "/api/v1/auth/logout";

    private final JsonMapper jsonMapper;
    private final Set<String> allowedPaths = new HashSet<>();

    public PasswordChangeRequiredFilter(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
        // Allow change-password POST and logout
        allowedPaths.add("POST:" + CHANGE_PASSWORD_PATH);
        allowedPaths.add("POST:" + LOGOUT_PATH);
        allowedPaths.add("GET:" + LOGOUT_PATH);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();

        // Skip if not authenticated or not a JWT
        if (auth == null || !(auth.getPrincipal() instanceof Jwt jwt)) {
            chain.doFilter(request, response);
            return;
        }

        // Check if pwd_change_required claim is present and true
        Boolean pwdChangeRequired = jwt.getClaimAsBoolean(SecurityClaims.PWD_CHANGE_REQUIRED);
        if (pwdChangeRequired == null || !pwdChangeRequired) {
            chain.doFilter(request, response);
            return;
        }

        // Check if this path is in the allowlist
        String pathKey = request.getMethod() + ":" + request.getRequestURI();
        if (allowedPaths.contains(pathKey)) {
            chain.doFilter(request, response);
            return;
        }

        // Block the request with 403 Forbidden
        respondPasswordChangeRequired(response);
    }

    private void respondPasswordChangeRequired(HttpServletResponse response) throws IOException {
        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);

        ApiResponse<Void> errorResponse = ApiResponse.error(
                IdentityConstants.PASSWORD_CHANGE_REQUIRED,
                IdentityConstants.PASSWORD_CHANGE_REQUIRED,
                null);

        response.getWriter().write(jsonMapper.writeValueAsString(errorResponse));
    }
}
