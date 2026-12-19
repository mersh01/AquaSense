@org.springframework.modulith.ApplicationModule(
        displayName = "Helpdesk",
        allowedDependencies = {
            "authorization :: api",
            "billing :: api",
            "device :: api",
            "file :: api",
            "maintenance :: api",
            "customer :: api",
            "identity :: api",
            "organization :: api",
            "platform :: api",
            "shared"
        })
package com.aquasense.helpdesk;