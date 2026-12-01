package com.pte.identity.internal.controller;

import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** P2: {@code POST /api/v1/users/bulk-staff} exists and is HOST_ADMIN-only, like the student bulk endpoint. */
class UserControllerBulkStaffEndpointTest {

    @Test
    void bulkStaffEndpointExistsAndIsRestrictedToHostAdmin() {
        Optional<Method> endpoint = Arrays.stream(UserController.class.getDeclaredMethods())
                .filter(method -> {
                    PostMapping mapping = method.getAnnotation(PostMapping.class);
                    return mapping != null && Arrays.asList(mapping.value()).contains("/bulk-staff");
                })
                .findFirst();

        assertThat(endpoint).as("POST /bulk-staff handler on UserController").isPresent();
        PreAuthorize security = endpoint.get().getAnnotation(PreAuthorize.class);
        assertThat(security).isNotNull();
        assertThat(security.value()).isEqualTo("hasRole('HOST_ADMIN')");
    }
}
