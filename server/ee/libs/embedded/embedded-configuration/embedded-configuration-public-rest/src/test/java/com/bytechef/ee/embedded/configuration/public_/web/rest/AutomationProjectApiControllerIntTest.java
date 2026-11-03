/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.public_.web.rest;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.embedded.configuration.dto.AutomationProjectDTO;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserWorkflowTemplateDTO;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectFacade;
import com.bytechef.ee.embedded.configuration.public_.web.rest.config.EmbeddedConfigurationPublicRestSharedMocks;
import com.bytechef.ee.embedded.configuration.public_.web.rest.config.EmbeddedConfigurationPublicRestTestConfiguration;
import com.bytechef.ee.embedded.configuration.public_.web.rest.config.WithMockConnectedUser;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.WorkflowInput;
import com.bytechef.platform.configuration.service.EnvironmentService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.client.MockMvcWebTestClient;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = EmbeddedConfigurationPublicRestTestConfiguration.class)
@TestPropertySource(properties = "bytechef.edition=ee")
@WebMvcTest(AutomationProjectApiController.class)
@EmbeddedConfigurationPublicRestSharedMocks
class AutomationProjectApiControllerIntTest {

    private static final String WORKFLOW_UUID = "workflow-uuid-001";
    private static final String EXTERNAL_USER_ID = "user@example.com";
    private static final long PROJECT_ID = 42L;

    @MockitoBean
    private AutomationProjectFacade automationProjectFacade;

    @MockitoBean
    private EnvironmentService environmentService;

    @Autowired
    private MockMvc mockMvc;

    private WebTestClient webTestClient;

    @BeforeEach
    void beforeEach() {
        this.webTestClient = MockMvcWebTestClient
            .bindTo(mockMvc)
            .build();

        when(environmentService.getEnvironment(any()))
            .thenReturn(Environment.PRODUCTION);
    }

    @Test
    @WithMockConnectedUser(externalUserId = EXTERNAL_USER_ID)
    void testGetFrontendProjectsReturnsPublishedProjectWithWorkflows() {
        ConnectedUserWorkflowTemplateDTO.Component componentDTO =
            new ConnectedUserWorkflowTemplateDTO.Component("gmail", "Gmail", "gmail-icon-svg");

        ConnectedUserWorkflowTemplateDTO workflowDTO = new ConnectedUserWorkflowTemplateDTO(
            WORKFLOW_UUID, "Welcome Email Workflow", "Sends a welcome email to new users", null,
            List.of(), List.of(componentDTO), List.of(), null);

        AutomationProjectDTO projectDTO = new AutomationProjectDTO(
            PROJECT_ID, "Onboarding Project", "New user onboarding automations", null, List.of(), true, 1, 1,
            List.of(workflowDTO), null, false, true, 0, null);

        when(automationProjectFacade.getPublishedProjects(EXTERNAL_USER_ID, Environment.PRODUCTION))
            .thenReturn(List.of(projectDTO));

        webTestClient
            .get()
            .uri("/v1/automation/projects")
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$[0].id")
            .isEqualTo(PROJECT_ID)
            .jsonPath("$[0].name")
            .isEqualTo("Onboarding Project")
            .jsonPath("$[0].description")
            .isEqualTo("New user onboarding automations")
            .jsonPath("$[0].workflowTemplates[0].id")
            .isEqualTo(WORKFLOW_UUID)
            .jsonPath("$[0].workflowTemplates[0].label")
            .isEqualTo("Welcome Email Workflow")
            .jsonPath("$[0].workflowTemplates[0].components[0].name")
            .isEqualTo("gmail")
            .jsonPath("$[0].workflowTemplates[0].components[0].title")
            .isEqualTo("Gmail")
            .jsonPath("$[0].workflowTemplates[0].components[0].icon")
            .isEqualTo("gmail-icon-svg");
    }

    @Test
    @WithMockConnectedUser(externalUserId = EXTERNAL_USER_ID)
    void testGetFrontendProjectsReportsWhetherATemplateAllowsMultipleCopies() {
        ConnectedUserWorkflowTemplateDTO manyCopiesWorkflowDTO = new ConnectedUserWorkflowTemplateDTO(
            WORKFLOW_UUID, "Agent template", null, null, List.of(), List.of(), List.of(), null, null, true);
        ConnectedUserWorkflowTemplateDTO oneCopyWorkflowDTO = new ConnectedUserWorkflowTemplateDTO(
            "b2c5d4e1-0000-4000-8000-000000000002", "Report", null, null, List.of(), List.of(), List.of(), null);

        AutomationProjectDTO projectDTO = new AutomationProjectDTO(
            PROJECT_ID, "Agents", null, null, List.of(), true, 1, 1,
            List.of(manyCopiesWorkflowDTO, oneCopyWorkflowDTO), null, false, true, 0, null);

        when(automationProjectFacade.getPublishedProjects(EXTERNAL_USER_ID, Environment.PRODUCTION))
            .thenReturn(List.of(projectDTO));

        webTestClient
            .get()
            .uri("/v1/automation/projects")
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$[0].workflowTemplates[0].multipleCopiesAllowed")
            .isEqualTo(true)
            .jsonPath("$[0].workflowTemplates[1].multipleCopiesAllowed")
            .isEqualTo(false);
    }

    @Test
    @WithMockConnectedUser(externalUserId = EXTERNAL_USER_ID)
    void testWorkflowTemplateCarriesReferencesAllowed() {
        ConnectedUserWorkflowTemplateDTO copyOnlyWorkflowDTO = new ConnectedUserWorkflowTemplateDTO(
            WORKFLOW_UUID, "Agent template", null, null, List.of(), List.of(), List.of(), null, null, false, false);
        ConnectedUserWorkflowTemplateDTO referenceWorkflowDTO = new ConnectedUserWorkflowTemplateDTO(
            "b2c5d4e1-0000-4000-8000-000000000002", "Report", null, null, List.of(), List.of(), List.of(), null);

        AutomationProjectDTO projectDTO = new AutomationProjectDTO(
            PROJECT_ID, "Agents", null, null, List.of(), true, 1, 1,
            List.of(copyOnlyWorkflowDTO, referenceWorkflowDTO), null, false, true, 0, null);

        when(automationProjectFacade.getPublishedProjects(EXTERNAL_USER_ID, Environment.PRODUCTION))
            .thenReturn(List.of(projectDTO));

        webTestClient
            .get()
            .uri("/v1/automation/projects")
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$[0].workflowTemplates[0].referencesAllowed")
            .isEqualTo(false)
            .jsonPath("$[0].workflowTemplates[1].referencesAllowed")
            .isEqualTo(true);
    }

    @Test
    @WithMockConnectedUser(externalUserId = EXTERNAL_USER_ID)
    void testGetFrontendProjectsMarksTheComponentsTheConfigurationProvides() {
        ConnectedUserWorkflowTemplateDTO.Component openAiComponent =
            new ConnectedUserWorkflowTemplateDTO.Component("openAi", "OpenAI", "openai-icon-svg", true, null, true);
        ConnectedUserWorkflowTemplateDTO.Component slackComponent =
            new ConnectedUserWorkflowTemplateDTO.Component("slack", "Slack", "slack-icon-svg", true, 8L, false);

        ConnectedUserWorkflowTemplateDTO workflowDTO = new ConnectedUserWorkflowTemplateDTO(
            WORKFLOW_UUID, "Summarize Email", null, null, List.of(), List.of(openAiComponent, slackComponent),
            List.of(
                new ConnectedUserWorkflowTemplateDTO.Input("model", "Model", "STRING", true),
                new ConnectedUserWorkflowTemplateDTO.Input("channel", "Channel", "STRING", true)),
            null);

        AutomationProjectDTO projectDTO = new AutomationProjectDTO(
            PROJECT_ID, "Email Project", null, null, List.of(), true, 1, 1, List.of(workflowDTO), null, false, true,
            0, null);

        when(automationProjectFacade.getPublishedProjects(EXTERNAL_USER_ID, Environment.PRODUCTION))
            .thenReturn(List.of(projectDTO));

        webTestClient
            .get()
            .uri("/v1/automation/projects")
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$[0].workflowTemplates[0].components[0].name")
            .isEqualTo("openAi")
            .jsonPath("$[0].workflowTemplates[0].components[0].provided")
            .isEqualTo(true)
            .jsonPath("$[0].workflowTemplates[0].components[1].name")
            .isEqualTo("slack")
            .jsonPath("$[0].workflowTemplates[0].components[1].provided")
            .isEqualTo(false)
            .jsonPath("$[0].workflowTemplates[0].inputs[0].name")
            .isEqualTo("model")
            .jsonPath("$[0].workflowTemplates[0].inputs[0].provided")
            .doesNotExist()
            .jsonPath("$[0].workflowTemplates[0].inputs[1].name")
            .isEqualTo("channel");
    }

    @Test
    @WithMockConnectedUser(externalUserId = EXTERNAL_USER_ID)
    void testGetFrontendProjectsListTheTriggerComponentsOfATemplateFirstAndOnce() {
        ConnectedUserWorkflowTemplateDTO.Component gmailComponent =
            new ConnectedUserWorkflowTemplateDTO.Component("gmail", "Gmail", "gmail-icon-svg", true, 7L);
        ConnectedUserWorkflowTemplateDTO.Component slackComponent =
            new ConnectedUserWorkflowTemplateDTO.Component("slack", "Slack", "slack-icon-svg", true, 8L);

        ConnectedUserWorkflowTemplateDTO workflowDTO = new ConnectedUserWorkflowTemplateDTO(
            WORKFLOW_UUID, "Notify Slack", null, null, List.of(gmailComponent),
            List.of(slackComponent, gmailComponent), List.of(), null);

        AutomationProjectDTO projectDTO = new AutomationProjectDTO(
            PROJECT_ID, "Slack Project", null, null, List.of(), true, 1, 1, List.of(workflowDTO), null, false, true,
            0, null);

        when(automationProjectFacade.getPublishedProjects(EXTERNAL_USER_ID, Environment.PRODUCTION))
            .thenReturn(List.of(projectDTO));

        webTestClient
            .get()
            .uri("/v1/automation/projects")
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$[0].workflowTemplates[0].components.length()")
            .isEqualTo(2)
            .jsonPath("$[0].workflowTemplates[0].components[0].name")
            .isEqualTo("gmail")
            .jsonPath("$[0].workflowTemplates[0].components[0].connectionRequired")
            .isEqualTo(true)
            .jsonPath("$[0].workflowTemplates[0].components[1].name")
            .isEqualTo("slack");
    }

    @Test
    @WithMockConnectedUser(externalUserId = EXTERNAL_USER_ID)
    void testGetFrontendProjectsExposesTheComponentInputReferenceOfATemplateInput() {
        ConnectedUserWorkflowTemplateDTO workflowDTO = new ConnectedUserWorkflowTemplateDTO(
            WORKFLOW_UUID, "Slack digest", null, null, List.of(), List.of(),
            List.of(
                new ConnectedUserWorkflowTemplateDTO.Input(
                    "channel", "Channel", "string", true,
                    new WorkflowInput.ComponentInputReference("slack", 1, "channel")),
                new ConnectedUserWorkflowTemplateDTO.Input("greeting", "Greeting", "string", false)),
            null);

        AutomationProjectDTO projectDTO = new AutomationProjectDTO(
            PROJECT_ID, "Slack Project", null, null, List.of(), true, 1, 1, List.of(workflowDTO), null, false, true,
            0, null);

        when(automationProjectFacade.getPublishedProjects(EXTERNAL_USER_ID, Environment.PRODUCTION))
            .thenReturn(List.of(projectDTO));

        webTestClient
            .get()
            .uri("/v1/automation/projects")
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$[0].workflowTemplates[0].inputs[0].componentReference.componentName")
            .isEqualTo("slack")
            .jsonPath("$[0].workflowTemplates[0].inputs[0].componentReference.componentVersion")
            .isEqualTo(1)
            .jsonPath("$[0].workflowTemplates[0].inputs[0].componentReference.groupName")
            .isEqualTo("channel")
            .jsonPath("$[0].workflowTemplates[0].inputs[1].componentReference")
            .doesNotExist();
    }

    @Test
    @WithMockConnectedUser(externalUserId = EXTERNAL_USER_ID)
    void testGetFrontendProjectsReturnsEmptyList() {
        when(automationProjectFacade.getPublishedProjects(EXTERNAL_USER_ID, Environment.PRODUCTION))
            .thenReturn(List.of());

        webTestClient
            .get()
            .uri("/v1/automation/projects")
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$")
            .isArray()
            .jsonPath("$.length()")
            .isEqualTo(0);
    }

    @Test
    @WithMockConnectedUser(externalUserId = EXTERNAL_USER_ID)
    void testGetFrontendProjectsUnpublishedProjectHasEmptyWorkflows() {
        AutomationProjectDTO unpublishedProjectDTO = new AutomationProjectDTO(
            PROJECT_ID + 1, "Draft Project", "A project with no published version", null, List.of(), false, 1, null,
            List.of(), null, false, true, 0, null);

        when(automationProjectFacade.getPublishedProjects(EXTERNAL_USER_ID, Environment.PRODUCTION))
            .thenReturn(List.of(unpublishedProjectDTO));

        webTestClient
            .get()
            .uri("/v1/automation/projects")
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$[0].id")
            .isEqualTo(PROJECT_ID + 1)
            .jsonPath("$[0].name")
            .isEqualTo("Draft Project")
            .jsonPath("$[0].workflowTemplates")
            .isArray()
            .jsonPath("$[0].workflowTemplates.length()")
            .isEqualTo(0);
    }

    @Test
    @WithMockConnectedUser(externalUserId = EXTERNAL_USER_ID)
    void testGetFrontendProjectsLeavesOutProjectsHiddenFromTheHub() {
        AutomationProjectDTO visibleProjectDTO = new AutomationProjectDTO(
            PROJECT_ID, "Visible Project", "Shown in the hub", null, List.of(), true, 1, 1, List.of(), null,
            false, true, 0, null);

        AutomationProjectDTO hiddenProjectDTO = new AutomationProjectDTO(
            PROJECT_ID + 1, "Hidden Project", "Not shown in the hub", null, List.of(), true, 1, 1, List.of(), null,
            false, false, 0, null);

        when(automationProjectFacade.getPublishedProjects(EXTERNAL_USER_ID, Environment.PRODUCTION))
            .thenReturn(List.of(visibleProjectDTO, hiddenProjectDTO));

        webTestClient
            .get()
            .uri("/v1/automation/projects")
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.length()")
            .isEqualTo(1)
            .jsonPath("$[0].id")
            .isEqualTo(PROJECT_ID)
            .jsonPath("$[0].automationHubVisible")
            .isEqualTo(true);

        verify(automationProjectFacade, never()).getPublishedProjects();
    }

    @Test
    @WithMockConnectedUser(externalUserId = EXTERNAL_USER_ID)
    void testGetProjectsLeavesOutProjectsHiddenFromTheHub() {
        AutomationProjectDTO visibleProjectDTO = new AutomationProjectDTO(
            PROJECT_ID, "Visible Project", "Shown in the hub", null, List.of(), true, 1, 1, List.of(), null,
            false, true, 0, null);

        AutomationProjectDTO hiddenProjectDTO = new AutomationProjectDTO(
            PROJECT_ID + 1, "Hidden Project", "Not shown in the hub", null, List.of(), true, 1, 1, List.of(), null,
            false, false, 0, null);

        when(automationProjectFacade.getPublishedProjects(EXTERNAL_USER_ID, Environment.PRODUCTION))
            .thenReturn(List.of(visibleProjectDTO, hiddenProjectDTO));

        webTestClient
            .get()
            .uri("/v1/" + EXTERNAL_USER_ID + "/automation/projects")
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.length()")
            .isEqualTo(1)
            .jsonPath("$[0].id")
            .isEqualTo(PROJECT_ID);
    }

    @Test
    @WithMockConnectedUser(externalUserId = EXTERNAL_USER_ID)
    void testGetFrontendWorkflowTemplateReturnsATemplateOfAProjectHiddenFromTheHub() {
        givenPublishedProject(false);

        webTestClient
            .get()
            .uri("/v1/automation/workflow-templates/" + WORKFLOW_UUID)
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.id")
            .isEqualTo(WORKFLOW_UUID)
            .jsonPath("$.label")
            .isEqualTo("Summarize Email")
            .jsonPath("$.components[0].name")
            .isEqualTo("openAi")
            .jsonPath("$.components[0].provided")
            .isEqualTo(true)
            .jsonPath("$.inputs[0].name")
            .isEqualTo("model")
            .jsonPath("$.inputs[0].provided")
            .doesNotExist();
    }

    @Test
    @WithMockConnectedUser(externalUserId = EXTERNAL_USER_ID)
    void testGetWorkflowTemplateReturnsATemplateOfAProjectListedInTheHub() {
        givenPublishedProject(true);

        webTestClient
            .get()
            .uri("/v1/" + EXTERNAL_USER_ID + "/automation/workflow-templates/" + WORKFLOW_UUID)
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody()
            .jsonPath("$.id")
            .isEqualTo(WORKFLOW_UUID)
            .jsonPath("$.inputs[1].name")
            .isEqualTo("channel");
    }

    @Test
    @WithMockConnectedUser(externalUserId = EXTERNAL_USER_ID)
    void testGetWorkflowTemplatesAnswerNotFoundForATemplateThatIsNotAvailableToTheConnectedUser() {
        givenPublishedProject(true);

        webTestClient
            .get()
            .uri("/v1/automation/workflow-templates/another-workflow-uuid")
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isNotFound();

        webTestClient
            .get()
            .uri("/v1/" + EXTERNAL_USER_ID + "/automation/workflow-templates/another-workflow-uuid")
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus()
            .isNotFound();
    }

    private void givenPublishedProject(boolean automationHubVisible) {
        ConnectedUserWorkflowTemplateDTO.Component openAiComponent =
            new ConnectedUserWorkflowTemplateDTO.Component("openAi", "OpenAI", "openai-icon-svg", true, null, true);

        ConnectedUserWorkflowTemplateDTO workflowDTO = new ConnectedUserWorkflowTemplateDTO(
            WORKFLOW_UUID, "Summarize Email", null, null, List.of(), List.of(openAiComponent),
            List.of(
                new ConnectedUserWorkflowTemplateDTO.Input("model", "Model", "STRING", true),
                new ConnectedUserWorkflowTemplateDTO.Input("channel", "Channel", "STRING", true)),
            null);

        AutomationProjectDTO projectDTO = new AutomationProjectDTO(
            PROJECT_ID, "Email Project", null, null, List.of(), true, 1, 1, List.of(workflowDTO), null, false,
            automationHubVisible, 0, null);

        when(automationProjectFacade.getPublishedProjects(EXTERNAL_USER_ID, Environment.PRODUCTION))
            .thenReturn(List.of(projectDTO));
    }
}
