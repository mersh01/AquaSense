package com.aquasense;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
class ModulithArchitectureTests {

    private final ApplicationModules modules = ApplicationModules.of(AquaSenseApplication.class);

    @Test
    void verifyModuleStructure() {
        modules.verify();
    }

}