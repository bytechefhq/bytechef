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
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;

import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ClassPlacementTest {

    @Test
    void testControllersAreInWebPackage() {
        ServerClasses.checkFrozen(
            classes()
                .that()
                .areMetaAnnotatedWith(CONTROLLER)
                .should()
                .resideInAnyPackage("..web.rest..", "..web.graphql..")
                .as("Controllers are in a web.rest or web.graphql package."));
    }

    @Test
    void testDataTransferObjectsAreInDtoPackage() {
        ServerClasses.checkFrozen(
            classes()
                .that()
                .haveSimpleNameEndingWith("DTO")
                .should()
                .resideInAPackage("..dto..")
                .as("Classes named *DTO are in a dto package."));
    }

    @Test
    void testEntitiesAreInDomainPackage() {
        ServerClasses.checkFrozen(
            classes()
                .that()
                .areAnnotatedWith("org.springframework.data.relational.core.mapping.Table")
                .should()
                .resideInAPackage("..domain..")
                .as("Classes annotated with @Table are in a domain package."));
    }

    @Test
    void testErrorTypesAreInExceptionPackage() {
        ServerClasses.checkFrozen(
            classes()
                .that()
                .haveSimpleNameEndingWith("ErrorType")
                .should()
                .resideInAPackage("..exception..")
                .as("Classes named *ErrorType are in an exception package."));
    }

    @Test
    void testExceptionsAreInExceptionPackage() {
        ServerClasses.checkFrozen(
            classes()
                .that()
                .haveSimpleNameEndingWith("Exception")
                .should()
                .resideInAPackage("..exception..")
                .as("Classes named *Exception are in an exception package."));
    }

    @Test
    void testFacadesAreInFacadePackage() {
        ServerClasses.checkFrozen(
            classes()
                .that()
                .haveSimpleNameEndingWith("Facade")
                .or()
                .haveSimpleNameEndingWith("FacadeImpl")
                .should()
                .resideInAPackage("..facade..")
                .as("Classes named *Facade or *FacadeImpl are in a facade package."));
    }

    @Test
    void testServicesAreInServicePackage() {
        ServerClasses.checkFrozen(
            classes()
                .that()
                .haveSimpleNameEndingWith("Service")
                .or()
                .haveSimpleNameEndingWith("ServiceImpl")
                .should()
                .resideInAPackage("..service..")
                .as("Classes named *Service or *ServiceImpl are in a service package."));
    }

    @Test
    void testSpringDataRepositoriesAreInRepositoryPackage() {
        ServerClasses.check(
            classes()
                .that()
                .areInterfaces()
                .and()
                .areAssignableTo("org.springframework.data.repository.Repository")
                .should()
                .resideInAPackage("..repository..")
                .as("Interfaces that extend a Spring Data Repository are in a repository package."));
    }
}
