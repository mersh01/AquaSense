@org.springframework.modulith.ApplicationModule(
        displayName = "Customer Portal",
        allowedDependencies = {
            "audit :: api",
            "billing :: api",
            "customer :: api",
            "device :: api",
            "identity :: api",
            "maintenance :: api",
            "payment :: api",
            "shared",
            "telemetry :: api"
        })
package com.aquasense.portal;
