@org.springframework.modulith.ApplicationModule(
        displayName = "Operational Alerts",
        allowedDependencies = {
            "authorization :: api",
            "customer :: api",
            "device :: api",
            "identity :: api",
            "organization :: api",
            "translation :: api",
            "shared"
        })
package com.aquasense.alert;
