@org.springframework.modulith.ApplicationModule(
        displayName = "Billing",
        allowedDependencies = {
            "customer :: api",
            "device :: api",
            "platform :: api",
            "telemetry :: api",
            "shared"
        }
)
package com.aquasense.billing;