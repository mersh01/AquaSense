@org.springframework.modulith.ApplicationModule(
        displayName = "Inventory",
        allowedDependencies = {
            "identity :: api",
            "organization :: api",
            "platform :: api",
            "shared"
        })
package com.aquasense.inventory;