@org.springframework.modulith.ApplicationModule(
        displayName = "Device",
        allowedDependencies = {
            "platform :: api",
            "customer :: api",
            "organization :: api",
            "identity :: api",
            "shared"
        }
)
package com.aquasense.device;