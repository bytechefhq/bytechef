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
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;

import com.tngtech.archunit.library.GeneralCodingRules;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class AnnotationPlacementTest {

    private static final String AUTOWIRED = "org.springframework.beans.factory.annotation.Autowired";
    private static final String POST_AUTHORIZE = "org.springframework.security.access.prepost.PostAuthorize";
    private static final String PRE_AUTHORIZE = "org.springframework.security.access.prepost.PreAuthorize";
    private static final String TRANSACTIONAL = "org.springframework.transaction.annotation.Transactional";

    @Test
    void testAuthorizationAnnotationsAreOnFacadeClassesOnly() {
        ServerClasses.check(
            noClasses()
                .that()
                .resideOutsideOfPackage("..facade..")
                .should()
                .beAnnotatedWith(PRE_AUTHORIZE)
                .orShould()
                .beAnnotatedWith(POST_AUTHORIZE)
                .as("@PreAuthorize and @PostAuthorize are set on facades only."));
    }

    @Test
    void testAuthorizationAnnotationsAreOnFacadeMethodsOnly() {
        ServerClasses.checkFrozen(
            noMethods()
                .that()
                .areDeclaredInClassesThat()
                .resideOutsideOfPackage("..facade..")
                .should()
                .beAnnotatedWith(PRE_AUTHORIZE)
                .orShould()
                .beAnnotatedWith(POST_AUTHORIZE)
                .as("@PreAuthorize and @PostAuthorize are set on facade methods only."));
    }

    @Test
    void testControllersAreNotTransactional() {
        ServerClasses.check(
            noClasses()
                .that()
                .areMetaAnnotatedWith(CONTROLLER)
                .should()
                .beAnnotatedWith(TRANSACTIONAL)
                .as("Controllers are not @Transactional. Put the transaction on a facade or a service."));
    }

    @Test
    void testControllerMethodsAreNotTransactional() {
        ServerClasses.check(
            noMethods()
                .that()
                .areDeclaredInClassesThat()
                .areMetaAnnotatedWith(CONTROLLER)
                .should()
                .beAnnotatedWith(TRANSACTIONAL)
                .as("Controller methods are not @Transactional. Put the transaction on a facade or a service."));
    }

    @Test
    void testFieldsAreNotInjected() {
        ServerClasses.checkFrozen(GeneralCodingRules.NO_CLASSES_SHOULD_USE_FIELD_INJECTION);
    }

    @Test
    void testMethodsAreNotInjected() {
        ServerClasses.checkFrozen(
            noMethods()
                .should()
                .beAnnotatedWith(AUTOWIRED)
                .as("Methods are not @Autowired. Inject through the constructor."));
    }

    @Test
    void testTransactionsAreOnServiceAndFacadeClassesOnly() {
        ServerClasses.checkFrozen(
            noClasses()
                .that()
                .resideOutsideOfPackages("..facade..", "..service..")
                .should()
                .beAnnotatedWith(TRANSACTIONAL)
                .as("@Transactional is set on services and facades only."));
    }

    @Test
    void testTransactionsAreOnServiceAndFacadeMethodsOnly() {
        ServerClasses.checkFrozen(
            noMethods()
                .that()
                .areDeclaredInClassesThat()
                .resideOutsideOfPackages("..facade..", "..service..")
                .should()
                .beAnnotatedWith(TRANSACTIONAL)
                .as("@Transactional is set on service and facade methods only."));
    }
}
