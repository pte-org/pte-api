@org.springframework.modulith.ApplicationModule(
        displayName = "Enrollment",
        allowedDependencies = {"shared", "identity", "tenancy", "tenancy::domain",
                "media", "media::response"})
package com.pte.enrollment;
