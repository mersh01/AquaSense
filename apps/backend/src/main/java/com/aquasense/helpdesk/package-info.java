@org.springframework.modulith.ApplicationModule(
        displayName = "Helpdesk",
        allowedDependencies = {
            "customer :: api",
            "identity :: api",
            "organization :: api",
            "platform :: api",
            "shared"
        })
package com.aquasense.helpdesk;