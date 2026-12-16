@org.springframework.modulith.ApplicationModule(
        displayName = "Inventory",
        allowedDependencies = {
            "device :: api",
            "identity :: api",
            "organization :: api",
            "platform :: api",
            "shared"
        })
package com.aquasense.inventory;