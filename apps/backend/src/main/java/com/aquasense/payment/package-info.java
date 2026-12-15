@org.springframework.modulith.ApplicationModule(
        displayName = "Payment",
        allowedDependencies = {"billing :: api", "identity :: api", "platform :: api", "shared"}
)
package com.aquasense.payment;