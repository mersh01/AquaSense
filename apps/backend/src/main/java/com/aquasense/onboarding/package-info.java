@org.springframework.modulith.ApplicationModule(
        displayName = "Onboarding",
        allowedDependencies = {
            "identity :: api",
            "authorization :: api",
            "organization :: api",
            "customer :: api",
            "platform :: api",
            "audit :: api",
            "translation :: api",
            "shared"
        })
package com.aquasense.onboarding;