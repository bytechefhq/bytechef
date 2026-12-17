/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.test.architecture;

import static com.bytechef.test.architecture.ServerClasses.CONTROLLER;
import static com.bytechef.test.architecture.ServerClasses.FACADE_PACKAGE;
import static com.bytechef.test.architecture.ServerClasses.REPOSITORY_PACKAGE;
import static com.bytechef.test.architecture.ServerClasses.SERVICE_PACKAGE;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ClassDependencyTest {

    private static final String ENTERPRISE_PACKAGE = "com.bytechef.ee..";

    @Test
    void testCommunityClassesDoNotDependOnEnterpriseClasses() {
        ServerClasses.check(
            noClasses()
                .that()
                .resideOutsideOfPackage(ENTERPRISE_PACKAGE)
                .should()
                .dependOnClassesThat()
                .resideInAPackage(ENTERPRISE_PACKAGE)
                .as("Classes outside com.bytechef.ee do not depend on classes in com.bytechef.ee."));
    }

    @Test
    void testControllersDoNotDependOnRepositories() {
        ServerClasses.check(
            noClasses()
                .that()
                .areMetaAnnotatedWith(CONTROLLER)
                .should()
                .dependOnClassesThat()
                .resideInAPackage(REPOSITORY_PACKAGE)
                .as("Controllers do not use repositories. Call a facade."));
    }

    @Test
    void testControllersDoNotDependOnServices() {
        ServerClasses.checkFrozen(
            noClasses()
                .that()
                .areMetaAnnotatedWith(CONTROLLER)
                .and()
                .resideOutsideOfPackage("..remote..")
                .should()
                .dependOnClassesThat()
                .resideInAPackage(SERVICE_PACKAGE)
                .as(
                    "Controllers call facades, not services. Remote controllers, which expose a service to the " +
                        "other apps, are the exception."));
    }

    @Test
    void testDomainClassesDoNotDependOnOtherLayers() {
        ServerClasses.check(
            noClasses()
                .that()
                .resideInAPackage("com.bytechef..domain..")
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(SERVICE_PACKAGE, FACADE_PACKAGE, REPOSITORY_PACKAGE, "com.bytechef..web..")
                .as("Domain classes do not depend on services, facades, repositories or controllers."));
    }

    @Test
    void testFacadesDoNotDependOnRepositories() {
        ServerClasses.checkFrozen(
            noClasses()
                .that()
                .resideInAPackage(FACADE_PACKAGE)
                .should()
                .dependOnClassesThat()
                .resideInAPackage(REPOSITORY_PACKAGE)
                .as("Facades do not use repositories. Call a service."));
    }

    @Test
    void testPackagesAreFreeOfCycles() {
        ServerClasses.checkFrozen(
            classes()
                .that()
                .resideInAPackage("com.bytechef.*..")
                .should(PackageCycles.notBeLinkedInACycle())
                .as("Packages do not depend on each other in a cycle."));
    }

    @Test
    void testRepositoriesAreUsedOnlyByServices() {
        ServerClasses.checkFrozen(
            classes()
                .that()
                .resideInAPackage(REPOSITORY_PACKAGE)
                .should()
                .onlyHaveDependentClassesThat()
                .resideInAnyPackage(SERVICE_PACKAGE, REPOSITORY_PACKAGE, "com.bytechef..config..")
                .as("Repositories are used only by services, other repositories and configuration classes."));
    }

    @Test
    void testToolsDoNotDependOnServices() {
        ServerClasses.checkFrozen(
            noClasses()
                .that()
                .resideInAPackage("com.bytechef..tool..")
                .should()
                .dependOnClassesThat()
                .resideInAPackage(SERVICE_PACKAGE)
                .as(
                    "Agent tools call facades, not services. When a tool needs an operation no facade exposes, add " +
                        "it to the facade."));
    }

    @Test
    void testServicesDoNotDependOnFacades() {
        ServerClasses.checkFrozen(
            noClasses()
                .that()
                .resideInAPackage(SERVICE_PACKAGE)
                .should()
                .dependOnClassesThat()
                .resideInAPackage(FACADE_PACKAGE)
                .as("Services do not use facades."));
    }
}
