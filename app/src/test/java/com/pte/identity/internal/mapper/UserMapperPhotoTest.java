package com.pte.identity.internal.mapper;

import com.pte.identity.domain.Role;
import com.pte.identity.domain.User;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class UserMapperPhotoTest {

    @Test
    void hasPhotoReflectsThePhotoReferenceWithoutLeakingIt() {
        User user = new User();
        user.setRoles(new HashSet<>(Set.of(Role.STUDENT)));

        assertThat(UserMapper.toResponse(user).hasPhoto()).isFalse();

        user.setPhotoMediaPublicId(UUID.randomUUID());
        assertThat(UserMapper.toResponse(user).hasPhoto()).isTrue();
    }
}
