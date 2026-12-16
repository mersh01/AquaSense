@org.springframework.modulith.ApplicationModule(
        displayName = "Maintenance",
        allowedDependencies = {
            "customer :: api",
            "device :: api",
            "authorization :: api",
            "identity :: api",
            "inventory :: api",
            "organization :: api",
            "platform :: api",
            "file :: api",
            "shared"
        })
package com.aquasense.maintenance;