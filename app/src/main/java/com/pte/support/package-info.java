@org.springframework.modulith.ApplicationModule(
        displayName = "Support",
        allowedDependencies = {"shared", "identity", "tenancy", "tenancy::domain",
                "itembank", "itembank::response", "session", "attempt"})
package com.pte.support;
