@org.springframework.modulith.ApplicationModule(
        displayName = "Field Work Review",
        allowedDependencies = {
            "audit :: api", "authorization :: api", "customer :: api", "device :: api",
            "file :: api", "identity :: api", "inventory :: api", "maintenance :: api",
            "telemetry :: api", "shared"
        })
package com.aquasense.fieldwork;
