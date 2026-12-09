package com.pte.identity;

import com.pte.identity.domain.Role;
import com.pte.identity.domain.User;
import com.pte.identity.internal.repository.UserRepository;
import com.pte.media.MediaService;
import com.pte.media.dto.response.StudentPhotoUrls;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

/** Reference-photo links of students, for screens that show a student next to other data (the proctor roster). */
@Service
public class StudentPhotoLookupService {

    private final UserRepository users;
    private final MediaService mediaService;

    public StudentPhotoLookupService(UserRepository users, MediaService mediaService) {
        this.users = users;
        this.mediaService = mediaService;
    }

    /**
     * Photo links by student public id, for the active students of the tenant that have a photo whose file still
     * exists. Students without a photo are absent from the map. One account query and one media lookup for the batch.
     */
    @Transactional(readOnly = true)
    public Map<UUID, StudentPhotoUrls> findPhotoUrls(UUID tenantId, Collection<UUID> studentPublicIds) {
        if (tenantId == null || studentPublicIds == null || studentPublicIds.isEmpty()) {
            return Map.of();
        }
        List<UUID> ids = studentPublicIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<UUID, UUID> mediaByStudent = users.findActiveByUsersAndOrganization(ids, tenantId).stream()
                .filter(User::isActive)
                .filter(user -> user.hasRole(Role.STUDENT))
                .filter(user -> user.getPhotoMediaPublicId() != null)
                .collect(Collectors.toMap(User::getPublicId, User::getPhotoMediaPublicId, (a, b) -> a));
        if (mediaByStudent.isEmpty()) {
            return Map.of();
        }
        Map<UUID, StudentPhotoUrls> byMedia = mediaService.studentPhotoUrls(mediaByStudent.values(), tenantId);
        Map<UUID, StudentPhotoUrls> result = new HashMap<>();
        mediaByStudent.forEach((student, media) -> {
            StudentPhotoUrls urls = byMedia.get(media);
            if (urls != null) {
                result.put(student, urls);
            }
        });
        return Map.copyOf(result);
    }
}
