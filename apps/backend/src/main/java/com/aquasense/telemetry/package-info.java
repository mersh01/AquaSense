@org.springframework.modulith.ApplicationModule(
        displayName = "Telemetry",
        allowedDependencies = {"device :: api", "identity :: api", "platform :: api", "shared"}
)
package com.aquasense.telemetry;