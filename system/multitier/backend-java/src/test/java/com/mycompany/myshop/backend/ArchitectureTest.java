package com.mycompany.myshop.backend;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(
        packages = "com.mycompany.myshop.backend",
        importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    private static final String API = "com.mycompany.myshop.backend.api..";
    private static final String CONFIG = "com.mycompany.myshop.backend.config..";
    private static final String CORE = "com.mycompany.myshop.backend.core..";
    private static final String ENTITIES = "com.mycompany.myshop.backend.core.entities..";
    private static final String REPOSITORIES = "com.mycompany.myshop.backend.core.repositories..";
    private static final String DTOS = "com.mycompany.myshop.backend.core.dtos..";
    private static final String SERVICES = "com.mycompany.myshop.backend.core.services..";

    @ArchTest
    static final ArchRule CORE_DOES_NOT_DEPEND_ON_THE_OUTER_LAYERS = noClasses()
            .that().resideInAPackage(CORE)
            .should().dependOnClassesThat().resideInAnyPackage(API, CONFIG)
            .because("core is the centre: the api and configuration depend on it, never the reverse");

    @ArchTest
    static final ArchRule CORE_IS_FREE_OF_SPRING_WEB = noClasses()
            .that().resideInAPackage(CORE)
            .should().dependOnClassesThat().resideInAnyPackage("org.springframework.web..", "org.springframework.http..")
            .because("HTTP concerns belong to the api package");

    @ArchTest
    static final ArchRule API_DOES_NOT_REACH_PERSISTENCE = noClasses()
            .that().resideInAPackage(API)
            .should().dependOnClassesThat().resideInAnyPackage(ENTITIES, REPOSITORIES)
            .because("the api goes through services and dtos, never straight to entities or repositories");

    @ArchTest
    static final ArchRule ENTITIES_DEPEND_ON_NO_OTHER_CORE_LAYER = noClasses()
            .that().resideInAPackage(ENTITIES)
            .should().dependOnClassesThat().resideInAnyPackage(REPOSITORIES, SERVICES, DTOS)
            .because("entities are the innermost layer");

    @ArchTest
    static final ArchRule REPOSITORIES_DO_NOT_DEPEND_ON_SERVICES_OR_DTOS = noClasses()
            .that().resideInAPackage(REPOSITORIES)
            .should().dependOnClassesThat().resideInAnyPackage(SERVICES, DTOS)
            .because("repositories sit below services");

    @ArchTest
    static final ArchRule PERSISTENCE_IS_CONFINED_TO_ENTITIES = noClasses()
            .that().resideOutsideOfPackage(ENTITIES)
            .should().dependOnClassesThat().resideInAPackage("jakarta.persistence..")
            .because("JPA mapping lives on the entities only");
}
