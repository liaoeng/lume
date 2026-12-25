package io.lume;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;

/**
 * Automated architectural guardrails enforcing Lume's modular monolith boundaries.
 */
class ArchitectureRulesTest {

    private static JavaClasses importedClasses;

    @BeforeAll
    static void importClasses() {
        importedClasses = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("io.lume");
    }

    @Test
    void frameworkShouldNotDependOnBusinessModules() {
        noClasses()
            .that().resideInAPackage("io.lume.framework..")
            .should().dependOnClassesThat().resideInAnyPackage("io.lume.iam..", "io.lume.platform..")
            .check(importedClasses);
    }

    @Test
    void iamShouldNotDependOnPlatform() {
        noClasses()
            .that().resideInAPackage("io.lume.iam..")
            .should().dependOnClassesThat().resideInAPackage("io.lume.platform..")
            .check(importedClasses);
    }

    @Test
    void platformMayOnlyDependOnIamApiPackage() {
        noClasses()
            .that().resideInAPackage("io.lume.platform..")
            .should().dependOnClassesThat().resideInAnyPackage(
                "io.lume.iam.application..",
                "io.lume.iam.domain..",
                "io.lume.iam.infrastructure..",
                "io.lume.iam.web.."
            )
            .check(importedClasses);
    }

    @Test
    void webControllersMustNotAccessPersistenceLayerDirectly() {
        noClasses()
            .that().resideInAPackage("..web..")
            .should().dependOnClassesThat().resideInAPackage("..infrastructure.persistence..")
            .check(importedClasses);
    }

    @Test
    void fieldInjectionWithAutowiredIsForbidden() {
        noFields()
            .should().beAnnotatedWith(Autowired.class)
            .check(importedClasses);
    }
}
