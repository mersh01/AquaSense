@org.springframework.modulith.ApplicationModule(
        displayName = "Customer",
        allowedDependencies = {
            "platform :: api",
            "identity :: api",
            "organization :: api",
            "gis :: api",
            "shared"
        }
)
package com.aquasense.customer;