@org.springframework.modulith.ApplicationModule(
        displayName = "Customer Portal",
        allowedDependencies = {
            "billing :: api",
            "customer :: api",
            "device :: api",
            "identity :: api",
            "shared",
            "telemetry :: api"
        })
package com.aquasense.portal;
