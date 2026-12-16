@org.springframework.modulith.ApplicationModule(
        displayName = "GIS",
        allowedDependencies = {
            "authorization :: api",
            "customer :: api",
            "device :: api",
            "maintenance :: api",
            "identity :: api",
            "organization :: api",
            "shared"
        })
package com.aquasense.gis;