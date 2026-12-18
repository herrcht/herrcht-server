package io.github.herrcht.apps;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModule;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.core.DependencyDepth;
import org.springframework.modulith.docs.Documenter;

import static org.assertj.core.api.Assertions.assertThat;

class ModularityTest {

    private static final ApplicationModules MODULES = ApplicationModules.of(HerrchtApplication.class);

    @Test
    @DisplayName("Should verify modular boundaries without cyclic dependencies or illegal internal access")
    void shouldVerifyModularStructure() {
        MODULES.verify();
    }

    @Test
    @DisplayName("Should register expected core application modules")
    void shouldExposeExpectedApplicationModules() {
        assertThat(MODULES.stream().map(ApplicationModule::getIdentifier))
                .map(Object::toString)
                .contains("game", "iam", "status", "shared");
    }

    @Test
    @DisplayName("Should keep shared kernel independent from domain modules")
    void shouldKeepSharedModuleIndependentFromDomainModules() {
        ApplicationModule sharedModule = MODULES.getModuleByName("shared").orElseThrow();

        assertThat(sharedModule.getDirectDependencies(MODULES).stream()
                .map(dep -> dep.getTargetModule().getIdentifier().toString()))
                .doesNotContain("game", "iam", "status");

        assertThat(sharedModule.getDependencies(MODULES, DependencyDepth.ALL).stream()
                .map(dep -> dep.getTargetModule().getIdentifier().toString()))
                .doesNotContain("game", "iam", "status");
    }

    @Test
    @DisplayName("Should generate valid Spring Modulith architecture diagrams without errors")
    void shouldGenerateModulithDocumentation() {
        new Documenter(MODULES)
                .writeModulesAsPlantUml()
                .writeIndividualModulesAsPlantUml();
    }
}