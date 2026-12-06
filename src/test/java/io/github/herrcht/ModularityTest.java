package io.github.herrcht;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ModularityTest {

    @Test
    @DisplayName("Deve verificar a estrutura modular da aplicação sem ciclos de dependência")
    void verifiesModularStructure() {
        ApplicationModules modules = ApplicationModules.of(HerrchtApplication.class);
        modules.verify();
    }
}