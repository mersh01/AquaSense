@org.springframework.modulith.ApplicationModule(
        displayName = "Telemetry",
        allowedDependencies = {"billing :: api", "device :: api", "platform :: api", "shared"}
)
package com.aquasense.telemetry;