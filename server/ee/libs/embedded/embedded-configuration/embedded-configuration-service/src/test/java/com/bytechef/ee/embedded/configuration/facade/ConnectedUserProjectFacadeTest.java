/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.embedded.configuration.domain.AutomationProjectConfiguration;
import com.bytechef.ee.embedded.configuration.domain.ConnectedUserProject;
import com.bytechef.ee.embedded.configuration.dto.AutomationProjectDTO;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserWorkflowTemplateDTO;
import com.bytechef.ee.embedded.configuration.exception.CodeWorkflowNotCopyableException;
import com.bytechef.ee.embedded.configuration.repository.ConnectedUserProjectWorkflowRepository;
import com.bytechef.ee.embedded.configuration.service.AutomationProjectService;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectService;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationService;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.service.EnvironmentService;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ConnectedUserProjectFacadeTest {

    private static final String EXTERNAL_USER_ID = "ext-user-1";
    private static final String WORKFLOW_UUID = "7d3c1a52-9b0e-4f7a-8c61-2e5f4b9d0a13";

    private final AutomationProjectConfigurationResolver automationProjectConfigurationResolver =
        mock(AutomationProjectConfigurationResolver.class);
    private final AutomationProjectFacade automationProjectFacade =
        mock(AutomationProjectFacade.class);
    private final AutomationProjectService automationProjectService = mock(AutomationProjectService.class);
    private final ConnectedUserProjectService connectedUserProjectService = mock(ConnectedUserProjectService.class);
    private final ConnectedUserProjectWorkflowManager connectedUserProjectWorkflowManager =
        mock(ConnectedUserProjectWorkflowManager.class);
    private final ConnectedUserProjectWorkflowService connectedUserProjectWorkflowService =
        mock(ConnectedUserProjectWorkflowService.class);
    private final ConnectedUserService connectedUserService = mock(ConnectedUserService.class);
    private final ProjectWorkflowService projectWorkflowService = mock(ProjectWorkflowService.class);
    private final WorkflowService workflowService = mock(WorkflowService.class);

    private final ComponentDefinitionService componentDefinitionService = mock(ComponentDefinitionService.class);
    private final IntegrationInstanceConfigurationService integrationInstanceConfigurationService =
        mock(IntegrationInstanceConfigurationService.class);
    private final IntegrationService integrationService = mock(IntegrationService.class);
    private final ConnectedUserProjectWorkflowRepository connectedUserProjectWorkflowRepository =
        mock(ConnectedUserProjectWorkflowRepository.class);
    private final ConnectedUserWorkflowValidator connectedUserWorkflowValidator =
        mock(ConnectedUserWorkflowValidator.class);
    private final EnvironmentService environmentService = mock(EnvironmentService.class);
    private final ProjectDeploymentFacade projectDeploymentFacade = mock(ProjectDeploymentFacade.class);
    private final ProjectDeploymentService projectDeploymentService = mock(ProjectDeploymentService.class);

    private ConnectedUserProjectFacadeImpl connectedUserProjectFacade;

    @BeforeEach
    void beforeEach() {
        connectedUserProjectFacade = new ConnectedUserProjectFacadeImpl(
            automationProjectConfigurationResolver, null, automationProjectFacade, automationProjectService,
            componentDefinitionService, null, connectedUserProjectService, null,
            connectedUserProjectWorkflowManager, connectedUserProjectWorkflowRepository,
            connectedUserProjectWorkflowService, null, null, connectedUserService, connectedUserWorkflowValidator,
            null, null, environmentService, integrationInstanceConfigurationService, integrationService, null, null,
            null, projectDeploymentFacade, projectDeploymentService, null, null, null, null, projectWorkflowService,
            null, null, workflowService, null, null);
    }

    @Test
    void testAllowedComponentsExcludeWorkflowManagement() {
        List<ComponentDefinition> componentDefinitions = List.of(
            newComponentDefinition("connectedUserWorkflow"), newComponentDefinition("crewline"),
            newComponentDefinition("logger"));

        when(integrationInstanceConfigurationService.getIntegrationInstanceConfigurations(Environment.PRODUCTION, true))
            .thenReturn(List.of());
        when(integrationService.getIntegrations(List.of())).thenReturn(List.of());
        when(componentDefinitionService.getComponentDefinitions()).thenReturn(componentDefinitions);

        Set<String> allowedComponentNames = connectedUserProjectFacade.resolveAllowedComponentNames(
            Environment.PRODUCTION);

        assertThat(allowedComponentNames)
            .contains("crewline", "logger")
            .doesNotContain("connectedUserWorkflow");
    }

    @Test
    void testCopyWorkflowTemplateCopiesAVisualTemplate() {
        givenCatalogProject(false);

        ConnectedUserProject connectedUserProject = new ConnectedUserProject();

        connectedUserProject.setId(1L);

        when(connectedUserProjectWorkflowManager.getOrCreateConnectedUserProject(EXTERNAL_USER_ID,
            Environment.PRODUCTION))
                .thenReturn(connectedUserProject);
        AutomationProjectConfiguration configuration = new AutomationProjectConfiguration();

        configuration.setEnabled(true);
        configuration.setProjectVersion(1);

        when(automationProjectConfigurationResolver.resolveAndAssign(any(), eq(1L)))
            .thenReturn(Optional.of(configuration));
        when(projectWorkflowService.getProjectWorkflows(1L, 1))
            .thenReturn(List.of(new ProjectWorkflow(1L, 1, "workflow-1", UUID.fromString(WORKFLOW_UUID))));
        when(workflowService.getWorkflow("workflow-1"))
            .thenReturn(new Workflow("{\"tasks\":[]}", Workflow.Format.JSON));
        when(connectedUserProjectWorkflowManager.createProjectWorkflow(
            eq(EXTERNAL_USER_ID), any(), eq(Environment.PRODUCTION), eq(WORKFLOW_UUID)))
                .thenReturn("copy-uuid");

        String copyWorkflowUuid = connectedUserProjectFacade.copyWorkflowTemplate(
            EXTERNAL_USER_ID, WORKFLOW_UUID, Environment.PRODUCTION);

        assertThat(copyWorkflowUuid).isEqualTo("copy-uuid");
    }

    @Test
    void testCopyWorkflowTemplateRejectsACodeWorkflowTemplate() {
        givenCatalogProject(true);

        assertThatThrownBy(
            () -> connectedUserProjectFacade.copyWorkflowTemplate(
                EXTERNAL_USER_ID, WORKFLOW_UUID, Environment.PRODUCTION))
                    .isInstanceOf(CodeWorkflowNotCopyableException.class);

        verify(connectedUserProjectWorkflowManager, never())
            .createProjectWorkflow(any(), any(), any(), any());
    }

    private static ComponentDefinition newComponentDefinition(String name) {
        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

        when(componentDefinition.getName()).thenReturn(name);
        when(componentDefinition.isConnectionRequired()).thenReturn(false);

        return componentDefinition;
    }

    private void givenCatalogProject(boolean codeWorkflowProject) {
        ConnectedUserWorkflowTemplateDTO workflowTemplate = new ConnectedUserWorkflowTemplateDTO(
            WORKFLOW_UUID, "Label", "Description", null, List.of(), List.of(), List.of(), null);

        when(automationProjectFacade.getPublishedProjects(EXTERNAL_USER_ID, Environment.PRODUCTION))
            .thenReturn(
                List.of(
                    new AutomationProjectDTO(
                        1L, "Catalog", "", null, List.of(), true, 1, 1, List.of(workflowTemplate), null,
                        codeWorkflowProject, true, 0, null)));
    }
}
