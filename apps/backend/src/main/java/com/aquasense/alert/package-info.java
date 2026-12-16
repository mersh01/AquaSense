@org.springframework.modulith.ApplicationModule(
        displayName = "Operational Alerts",
        allowedDependencies = {
            "authorization :: api",
            "identity :: api",
            "organization :: api",
            "shared"
        })
package com.aquasense.alert;
