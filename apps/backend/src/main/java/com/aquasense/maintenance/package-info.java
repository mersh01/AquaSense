@org.springframework.modulith.ApplicationModule(
        displayName = "Maintenance",
        allowedDependencies = {
            "customer :: api",
            "device :: api",
            "authorization :: api",
            "identity :: api",
            "organization :: api",
            "platform :: api",
            "shared"
        })
package com.aquasense.maintenance;