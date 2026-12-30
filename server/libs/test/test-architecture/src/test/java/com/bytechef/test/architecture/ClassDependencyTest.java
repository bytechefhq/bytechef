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

import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ClassDependencyTest {

    private static final String APPROVAL_LOCK_METHOD = "ProjectDeploymentFacade.fetchAgentApprovalLockReason";
    private static final Set<String> DEPLOYED_VERSION_METHODS = Set.of(
        "A2aProjectFacade.createA2aProject", "A2aProjectFacade.updateA2aProject",
        "A2aProjectWorkflowFacade.updateA2aProjectWorkflowEnabled", "A2aServerFacade.updateA2aServer",
        "ApiCollectionFacade.createApiCollection", "ApiCollectionFacade.updateApiCollection",
        "McpProjectFacade.cloneMcpProject", "McpProjectFacade.createMcpProject", "McpProjectFacade.updateMcpProject",
        "ProjectDeploymentFacade.changeProjectDeploymentVersion", "ProjectDeploymentFacade.createProjectDeployment",
        "ProjectDeploymentFacade.deployProject", "ProjectDeploymentFacade.enableProjectDeployment",
        "ProjectDeploymentFacade.enableProjectDeploymentWorkflow",
        "ProjectDeploymentFacade.saveProjectDeploymentWorkflow", "ProjectDeploymentFacade.updateProjectDeployment",
        "ProjectDeploymentFacade.updateProjectDeploymentWorkflow", "WorkspaceMcpServerFacade.updateWorkspaceMcpServer");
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
                .dependOnClassesThat(ServerClasses.repositoryClasses())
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
        ServerClasses.check(
            noClasses()
                .that()
                .resideInAPackage(FACADE_PACKAGE)
                .should()
                .dependOnClassesThat(ServerClasses.repositoryClasses())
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
                .that(ServerClasses.repositoryClasses())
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
    void testToolsThatChooseOrEnableADeployedVersionCheckTheApprovalLock() {
        ServerClasses.check(
            classes()
                .that()
                .resideInAPackage("com.bytechef..tool..")
                .should(ServerClasses.callWhenCalling(APPROVAL_LOCK_METHOD, DEPLOYED_VERSION_METHODS))
                .as(
                    "Agent tools that choose the version of a deployment, or switch one on, call " +
                        "ProjectDeploymentFacade.fetchAgentApprovalLockReason, so an AI model cannot undo the limits on "
                        +
                        "who can answer the approvals of an agent."));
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
