@org.springframework.modulith.ApplicationModule(
        displayName = "Telemetry",
        allowedDependencies = {"alert :: api", "device :: api", "identity :: api", "platform :: api", "shared"}
)
package com.aquasense.telemetry;