/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.promotion.plan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.automation.apiplatform.configuration.domain.ApiCollection;
import com.bytechef.ee.automation.apiplatform.configuration.service.ApiCollectionService;
import com.bytechef.ee.automation.app.domain.AppApiCollection;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppWorkflow;
import com.bytechef.ee.automation.app.promotion.plan.AppBindingReferenceTranslator.TranslatedApiCollection;
import com.bytechef.ee.automation.app.promotion.plan.AppBindingReferenceTranslator.TranslatedWorkflow;
import com.bytechef.ee.automation.app.promotion.plan.AppBindingReferenceTranslator.VersionMismatch;
import com.bytechef.ee.automation.app.security.AppProjectVisibility;
import com.bytechef.ee.automation.app.workflow.AppBindableApiCollections;
import com.bytechef.ee.automation.app.workflow.AppBindableApiCollections.BindableApiCollection;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver.CallableWorkflow;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(MockitoExtension.class)
class AppBindingReferenceTranslatorTest {

    private static final UUID COLLECTION_LINEAGE_UUID = UUID.fromString("0b5e2e6a-3c1d-4f7a-9b2e-6d8c4a1f3e5b");
    private static final UUID DEPLOYMENT_UUID = UUID.fromString("4a7d1c2e-8b3f-4e6a-a1d9-5c2b7e8f0a13");
    private static final long SOURCE_DEPLOYMENT_ID = 300L;
    private static final long TARGET_DEPLOYMENT_ID = 400L;
    private static final Environment TARGET_ENVIRONMENT = Environment.PRODUCTION;
    private static final long WORKSPACE_ID = 7L;
    private static final String WORKFLOW_UUID = "workflow-uuid";

    @Mock
    private ApiCollectionService apiCollectionService;

    @Mock
    private AppBindableApiCollections appBindableApiCollections;

    @Mock
    private AppCallableWorkflowResolver appCallableWorkflowResolver;

    @Mock
    private AppProjectVisibility appProjectVisibility;

    @Mock
    private ProjectDeploymentService projectDeploymentService;

    @Mock
    private ProjectService projectService;

    @Mock
    private ProjectWorkflowService projectWorkflowService;

    private AppBindingReferenceTranslator appBindingReferenceTranslator;
    private Project project;
    private AppInstance target;
    private ProjectDeployment targetProjectDeployment;

    @BeforeEach
    void beforeEach() {
        appBindingReferenceTranslator = new AppBindingReferenceTranslator(
            apiCollectionService, appBindableApiCollections, appCallableWorkflowResolver, appProjectVisibility,
            projectDeploymentService, projectService, projectWorkflowService);

        target = new AppInstance();

        target.setEnvironment(TARGET_ENVIRONMENT);
        target.setId(2L);
        target.setWorkspaceId(WORKSPACE_ID);

        project = new Project();

        project.setId(30L);
        project.setName("Tickets");

        ProjectDeployment sourceProjectDeployment =
            projectDeployment(SOURCE_DEPLOYMENT_ID, Environment.DEVELOPMENT, 5);

        targetProjectDeployment = projectDeployment(TARGET_DEPLOYMENT_ID, TARGET_ENVIRONMENT, 5);

        lenient().when(projectDeploymentService.fetchProjectDeployment(SOURCE_DEPLOYMENT_ID))
            .thenReturn(Optional.of(sourceProjectDeployment));
        lenient().when(projectDeploymentService.fetchProjectDeployment(DEPLOYMENT_UUID, TARGET_ENVIRONMENT))
            .thenReturn(Optional.of(targetProjectDeployment));
        lenient().when(projectService.fetchProject(30L))
            .thenReturn(Optional.of(project));
        lenient().when(appProjectVisibility.isVisible(WORKSPACE_ID, project))
            .thenReturn(true);
        lenient().when(projectWorkflowService.fetchProjectWorkflowWorkflowId(TARGET_DEPLOYMENT_ID, WORKFLOW_UUID))
            .thenReturn(Optional.of("workflow-id"));
        lenient()
            .when(appCallableWorkflowResolver.resolve(WORKSPACE_ID, TARGET_ENVIRONMENT, TARGET_DEPLOYMENT_ID,
                WORKFLOW_UUID))
            .thenReturn(Optional.of(callableWorkflow()));
    }

    @Test
    void testWorkflowTranslatesToTheCounterpartDeploymentAndWorkflow() {
        TranslatedWorkflow translatedWorkflow =
            appBindingReferenceTranslator.translateWorkflow(sourceWorkflow(), target);

        assertThat(translatedWorkflow.isSkipped()).isFalse();
        assertThat(translatedWorkflow.projectDeploymentId()).isEqualTo(TARGET_DEPLOYMENT_ID);
        assertThat(translatedWorkflow.deploymentUuid()).isEqualTo(DEPLOYMENT_UUID);
        assertThat(translatedWorkflow.workflowUuid()).isEqualTo(WORKFLOW_UUID);
        assertThat(translatedWorkflow.versionMismatch()).isNull();
    }

    @Test
    void testWorkflowWithoutCounterpartWarnsPromoteTheDeploymentFirst() {
        when(projectDeploymentService.fetchProjectDeployment(DEPLOYMENT_UUID, TARGET_ENVIRONMENT))
            .thenReturn(Optional.empty());

        TranslatedWorkflow translatedWorkflow =
            appBindingReferenceTranslator.translateWorkflow(sourceWorkflow(), target);

        assertThat(translatedWorkflow.isSkipped()).isTrue();
        assertThat(translatedWorkflow.skipWarning()).contains("createTicket")
            .contains("Production")
            .contains("promote the deployment first");
    }

    @Test
    void testWorkflowMissingFromTheCounterpartWarnsPromoteTheDeploymentFirst() {
        when(projectWorkflowService.fetchProjectWorkflowWorkflowId(TARGET_DEPLOYMENT_ID, WORKFLOW_UUID))
            .thenReturn(Optional.empty());
        when(appCallableWorkflowResolver.resolve(WORKSPACE_ID, TARGET_ENVIRONMENT, TARGET_DEPLOYMENT_ID, WORKFLOW_UUID))
            .thenReturn(Optional.empty());

        TranslatedWorkflow translatedWorkflow =
            appBindingReferenceTranslator.translateWorkflow(sourceWorkflow(), target);

        assertThat(translatedWorkflow.skipWarning()).contains("promote the deployment first");
    }

    @Test
    void testWorkflowNotCallableWarnsEnableTheDeployment() {
        when(appCallableWorkflowResolver.resolve(WORKSPACE_ID, TARGET_ENVIRONMENT, TARGET_DEPLOYMENT_ID, WORKFLOW_UUID))
            .thenReturn(Optional.empty());

        TranslatedWorkflow translatedWorkflow =
            appBindingReferenceTranslator.translateWorkflow(sourceWorkflow(), target);

        assertThat(translatedWorkflow.isSkipped()).isTrue();
        assertThat(translatedWorkflow.skipWarning()).contains("createTicket")
            .contains("enable the deployment");
    }

    @Test
    void testWorkflowOfAnInvisibleProjectWarnsYouCannotSeeIt() {
        when(appProjectVisibility.isVisible(WORKSPACE_ID, project)).thenReturn(false);

        TranslatedWorkflow translatedWorkflow =
            appBindingReferenceTranslator.translateWorkflow(sourceWorkflow(), target);

        assertThat(translatedWorkflow.isSkipped()).isTrue();
        assertThat(translatedWorkflow.skipWarning()).contains("you cannot see project Tickets");
    }

    @Test
    void testOlderTargetProjectVersionProducesAVersionMismatch() {
        targetProjectDeployment.setProjectVersion(3);

        TranslatedWorkflow translatedWorkflow =
            appBindingReferenceTranslator.translateWorkflow(sourceWorkflow(), target);

        assertThat(translatedWorkflow.isSkipped()).isFalse();
        assertThat(translatedWorkflow.versionMismatch())
            .isEqualTo(new VersionMismatch(DEPLOYMENT_UUID, "Tickets deployment", 5, 3));
    }

    @Test
    void testNewerTargetProjectVersionIsNoMismatch() {
        targetProjectDeployment.setProjectVersion(6);

        TranslatedWorkflow translatedWorkflow =
            appBindingReferenceTranslator.translateWorkflow(sourceWorkflow(), target);

        assertThat(translatedWorkflow.versionMismatch()).isNull();
    }

    @Test
    void testApiCollectionTranslatesByLineage() {
        ApiCollection targetApiCollection = mockApiCollections();

        when(appBindableApiCollections.getVisibleBindableApiCollections(WORKSPACE_ID, TARGET_ENVIRONMENT))
            .thenReturn(List.of(new BindableApiCollection(targetApiCollection, targetProjectDeployment, project)));

        TranslatedApiCollection translatedApiCollection =
            appBindingReferenceTranslator.translateApiCollection(sourceApiCollection(), target);

        assertThat(translatedApiCollection.isSkipped()).isFalse();
        assertThat(translatedApiCollection.apiCollectionId()).isEqualTo(600L);
        assertThat(translatedApiCollection.lineageUuid()).isEqualTo(COLLECTION_LINEAGE_UUID);
        assertThat(translatedApiCollection.name()).isEqualTo("Tickets API");
    }

    @Test
    void testApiCollectionWithoutCounterpartWarnsPromoteItFirst() {
        mockApiCollections();

        when(apiCollectionService.fetchApiCollection(COLLECTION_LINEAGE_UUID, TARGET_ENVIRONMENT))
            .thenReturn(Optional.empty());

        TranslatedApiCollection translatedApiCollection =
            appBindingReferenceTranslator.translateApiCollection(sourceApiCollection(), target);

        assertThat(translatedApiCollection.isSkipped()).isTrue();
        assertThat(translatedApiCollection.lineageUuid()).isEqualTo(COLLECTION_LINEAGE_UUID);
        assertThat(translatedApiCollection.skipWarning())
            .isEqualTo("API collection Tickets API does not exist in Production; promote it first");
    }

    @Test
    void testInvisibleApiCollectionWarns() {
        mockApiCollections();

        when(appBindableApiCollections.getVisibleBindableApiCollections(WORKSPACE_ID, TARGET_ENVIRONMENT))
            .thenReturn(List.of());

        TranslatedApiCollection translatedApiCollection =
            appBindingReferenceTranslator.translateApiCollection(sourceApiCollection(), target);

        assertThat(translatedApiCollection.isSkipped()).isTrue();
        assertThat(translatedApiCollection.lineageUuid()).isEqualTo(COLLECTION_LINEAGE_UUID);
        assertThat(translatedApiCollection.skipWarning()).contains("Tickets API")
            .contains("you cannot see it");
    }

    private ApiCollection mockApiCollections() {
        ApiCollection sourceApiCollection = apiCollection(500L, "Tickets API");
        ApiCollection targetApiCollection = apiCollection(600L, "Tickets API");

        when(apiCollectionService.fetchApiCollection(500L)).thenReturn(Optional.of(sourceApiCollection));
        when(apiCollectionService.fetchApiCollection(COLLECTION_LINEAGE_UUID, TARGET_ENVIRONMENT))
            .thenReturn(Optional.of(targetApiCollection));

        return targetApiCollection;
    }

    private static ApiCollection apiCollection(long id, String name) {
        ApiCollection apiCollection = new ApiCollection();

        apiCollection.setId(id);
        apiCollection.setName(name);
        apiCollection.setUuid(COLLECTION_LINEAGE_UUID);

        return apiCollection;
    }

    private static CallableWorkflow callableWorkflow() {
        return new CallableWorkflow("workflow-id", "callWorkflow", "Create ticket", null, null, null, Map.of());
    }

    private static ProjectDeployment projectDeployment(long id, Environment environment, int projectVersion) {
        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setEnabled(true);
        projectDeployment.setEnvironment(environment);
        projectDeployment.setId(id);
        projectDeployment.setName("Tickets deployment");
        projectDeployment.setProjectId(30L);
        projectDeployment.setProjectVersion(projectVersion);
        projectDeployment.setUuid(DEPLOYMENT_UUID);

        return projectDeployment;
    }

    private static AppApiCollection sourceApiCollection() {
        AppApiCollection appApiCollection = new AppApiCollection();

        appApiCollection.setApiCollectionId(500L);

        return appApiCollection;
    }

    private static AppWorkflow sourceWorkflow() {
        AppWorkflow appWorkflow = new AppWorkflow();

        appWorkflow.setProjectDeploymentId(SOURCE_DEPLOYMENT_ID);
        appWorkflow.setWorkflowKey("createTicket");
        appWorkflow.setWorkflowUuid(WORKFLOW_UUID);

        return appWorkflow;
    }
}
