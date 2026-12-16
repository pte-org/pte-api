package com.pte.identity;

import com.pte.identity.internal.repository.UserRepository;
import com.pte.shared.media.MediaReferenceSource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;

/**
 * Identity side of {@link MediaReferenceSource}: a student's reference photo is kept while an account still names it,
 * so the unused-media purge never removes a photo that is in use.
 */
@Service
public class StudentPhotoMediaReferenceService implements MediaReferenceSource {

    private final UserRepository users;

    public StudentPhotoMediaReferenceService(UserRepository users) {
        this.users = users;
    }

    @Transactional(readOnly = true)
    @Override
    public Set<UUID> findReferencedMedia(Collection<UUID> mediaPublicIds) {
        if (mediaPublicIds == null || mediaPublicIds.isEmpty()) {
            return Set.of();
        }
        return Set.copyOf(users.findUsedPhotoMediaIds(mediaPublicIds));
    }
}
