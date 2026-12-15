@org.springframework.modulith.ApplicationModule(
        displayName = "Authorization",
        allowedDependencies = {"identity :: api", "organization :: api", "shared"}
)
package com.aquasense.authorization;