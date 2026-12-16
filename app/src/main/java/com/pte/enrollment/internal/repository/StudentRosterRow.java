package com.pte.enrollment.internal.repository;

import java.time.Instant;
/** Read-only tuple returned by the single-query student roster search. */
public interface StudentRosterRow {

    String getStudentPublicId();

    String getEmail();

    String getFullName();

    String getStudentCode();

    String getPhone();

    String getStatus();

    Instant getCreatedAt();

    String getProgramPublicId();

    String getProgramName();

    String getClassPublicId();

    String getClassName();

    String getUsername();

    boolean getMustChangePassword();

    /** Public id of the student's reference photo in the media module; null when none has been uploaded. */
    String getPhotoMediaPublicId();
}
