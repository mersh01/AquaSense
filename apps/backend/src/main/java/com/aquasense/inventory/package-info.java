@org.springframework.modulith.ApplicationModule(
        displayName = "Inventory",
        allowedDependencies = {
            "authorization :: api",
            "customer :: api",
            "device :: api",
            "identity :: api",
            "organization :: api",
            "platform :: api",
            "shared"
        })
package com.aquasense.inventory;