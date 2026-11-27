package com.threadtrace;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * Requirement C6 (Architecture rules as tests):
 * Enforces module and layer boundaries across ThreadTrace modules.
 */
class ArchitectureBoundaryTest {

    private final JavaClasses importedClasses = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.threadtrace");

    @Test
    @DisplayName("C6-1: Party module must not depend on Passport, BulkImport, or Audience modules")
    void partyModuleShouldBeIndependentOfDownstreamModules() {
        ArchRule rule = noClasses()
                .that().resideInAPackage("..party..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("..passport..", "..bulkimport..", "..audience..");
        rule.check(importedClasses);
    }

    @Test
    @DisplayName("C6-2: Evidence module must not directly depend on Passport module (uses Observer events instead)")
    void evidenceModuleMustBeDecoupledFromPassportModule() {
        ArchRule rule = noClasses()
                .that().resideInAPackage("..evidence..")
                .should().dependOnClassesThat()
                .resideInAPackage("..passport..");
        rule.check(importedClasses);
    }

    @Test
    @DisplayName("C6-3: Domain classes must not depend on Web/Controller layer")
    void domainMustNotDependOnApiControllers() {
        ArchRule rule = noClasses()
                .that().resideInAPackage("..domain..")
                .should().dependOnClassesThat()
                .haveSimpleNameEndingWith("Controller");
        rule.check(importedClasses);
    }

    @Test
    @DisplayName("C6-4: All REST controllers must reside in api or trace packages")
    void controllersMustResideInApiOrTracePackages() {
        ArchRule rule = classes()
                .that().haveSimpleNameEndingWith("Controller")
                .should().resideInAnyPackage("..api..", "..trace..");
        rule.check(importedClasses);
    }
}
