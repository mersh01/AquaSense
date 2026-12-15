@org.springframework.modulith.ApplicationModule(
        displayName = "Billing",
        allowedDependencies = {"device :: api", "platform :: api", "telemetry :: api", "shared"}
)
package com.aquasense.billing;