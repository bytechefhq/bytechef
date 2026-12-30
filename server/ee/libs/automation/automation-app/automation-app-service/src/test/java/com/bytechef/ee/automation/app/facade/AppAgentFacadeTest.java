/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.bytechef.automation.ai.agent.domain.AiAgent;
import com.bytechef.automation.ai.agent.service.AiAgentService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.agent.AppAgentAbilitiesReader;
import com.bytechef.ee.automation.app.agent.AppAgentResolver;
import com.bytechef.ee.automation.app.agent.AppAgentResolver.ResolvedAgent;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppAgent;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.domain.AppWorkflow;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Approval;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Block;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Kind;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Source;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.State;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Tool;
import com.bytechef.ee.automation.app.dto.AppAgentDTO;
import com.bytechef.ee.automation.app.dto.AppBindableAgentDTO;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.reach.AppLiveVersions;
import com.bytechef.ee.automation.app.security.AppProjectAccess;
import com.bytechef.ee.automation.app.service.AppAgentService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.ee.automation.app.service.AppWorkflowService;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver.BindableWorkflow;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver.CallableWorkflow;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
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
@ExtendWith({
    MockitoExtension.class, ObjectMapperSetupExtension.class
})
class AppAgentFacadeTest {

    private static final long APP_ID = 2L;
    private static final long APP_INSTANCE_ID = 1L;
    private static final long OTHER_DEPLOYMENT_ID = 11L;
    private static final long OTHER_PROJECT_ID = 4L;
    private static final UUID OTHER_PROJECT_UUID = UUID.fromString("44444444-4444-4444-8444-444444444444");
    private static final String OTHER_UUID = "0b0f3a3e-0000-4000-8000-000000000002";
    private static final long OWN_DEPLOYMENT_ID = 90L;
    private static final long OWN_PROJECT_ID = 3L;
    private static final UUID OWN_PROJECT_UUID = UUID.fromString("33333333-3333-4333-8333-333333333333");
    private static final String OWN_UUID = "0b0f3a3e-0000-4000-8000-000000000001";
    private static final int PROJECT_VERSION = 5;
    private static final long WORKSPACE_ID = 7L;

    @Mock
    private AiAgentService aiAgentService;

    @Mock
    private AppAgentAbilitiesReader appAgentAbilitiesReader;

    @Mock
    private AppAgentResolver appAgentResolver;

    @Mock
    private AppAgentService appAgentService;

    @Mock
    private AppCallableWorkflowResolver appCallableWorkflowResolver;

    @Mock
    private AppInstanceService appInstanceService;

    @Mock
    private AppLiveVersions appLiveVersions;

    @Mock
    private AppProjectAccess appProjectAccess;

    @Mock
    private AppService appService;

    @Mock
    private AppVersionService appVersionService;

    @Mock
    private AppWorkflowService appWorkflowService;

    @Mock
    private ProjectService projectService;

    @Mock
    private ProjectWorkflowService projectWorkflowService;

    private AppAgentFacade appAgentFacade;
    private AppInstance appInstance;
    private Project otherProject;
    private Project ownProject;

    @BeforeEach
    void beforeEach() {
        appAgentFacade = new AppAgentFacadeImpl(
            aiAgentService, appAgentAbilitiesReader, appAgentResolver, appAgentService, appCallableWorkflowResolver,
            appInstanceService, appLiveVersions, appProjectAccess, appService, appVersionService, appWorkflowService,
            projectService, projectWorkflowService);

        appInstance = new AppInstance();

        appInstance.setAppId(APP_ID);
        appInstance.setEnvironment(Environment.PRODUCTION);
        appInstance.setId(APP_INSTANCE_ID);
        appInstance.setProjectDeploymentId(OWN_DEPLOYMENT_ID);
        appInstance.setProjectId(OWN_PROJECT_ID);
        appInstance.setProjectUuid(OWN_PROJECT_UUID.toString());
        appInstance.setWorkspaceId(WORKSPACE_ID);

        lenient()
            .when(appInstanceService.getAppInstance(APP_INSTANCE_ID))
            .thenReturn(appInstance);

        otherProject = stubProject(OTHER_PROJECT_ID, OTHER_PROJECT_UUID, "Support");
        ownProject = stubProject(OWN_PROJECT_ID, OWN_PROJECT_UUID, "Shop");

        stubAgentWorkflow(OWN_PROJECT_ID, OWN_UUID, "own-draft");
        stubAgentWorkflow(OTHER_PROJECT_ID, OTHER_UUID, "other-draft");

        lenient()
            .when(appAgentAbilitiesReader.fetchPublishedWorkflowId(otherProject, OTHER_UUID))
            .thenReturn(Optional.of("other-published"));

        stubAbilities("own-draft", Source.DRAFT, "draftTool");
        stubAbilities("own-version-5", Source.PUBLISHED, "deleteRows");
        stubAbilities("own-deployed", Source.DEPLOYED, "deployedTool");
        stubAbilities("other-deployed", Source.DEPLOYED, "deployedTool");
        stubAbilities("other-published", Source.PUBLISHED, "publishedTool");
    }

    @Test
    void testAgentsOfTheDraft() {
        stubApp(needs(
            Map.of(), Map.of(
                "helper", new AgentNeed(OWN_PROJECT_UUID, OWN_UUID, "Helper"),
                "other", new AgentNeed(OTHER_PROJECT_UUID, OTHER_UUID, "Other"))));

        assertThat(appAgentFacade.getAppAgents(APP_ID)).containsExactlyInAnyOrder(
            new AppAgentDTO(
                "helper", OWN_PROJECT_UUID, "Shop", OWN_UUID, null, false, abilities(Source.DRAFT, "draftTool")),
            new AppAgentDTO(
                "other", OTHER_PROJECT_UUID, "Support", OTHER_UUID, null, false,
                abilities(Source.PUBLISHED, "publishedTool")));
    }

    @Test
    void testToolsAreHiddenWithoutAgentView() {
        lenient()
            .when(appProjectAccess.isAgentVisible(ownProject))
            .thenReturn(false);
        stubApp(needs(Map.of(), Map.of("helper", new AgentNeed(OWN_PROJECT_UUID, OWN_UUID, "Helper"))));

        assertThat(appAgentFacade.getAppAgents(APP_ID)).containsExactly(
            new AppAgentDTO(
                "helper", OWN_PROJECT_UUID, "Shop", OWN_UUID, null, false, AppAgentAbilitiesDTO.hidden("Helper")));

        verifyNoInteractions(appAgentAbilitiesReader);
    }

    @Test
    void testProjectNameIsLeftOutForAProjectTheCallerCannotSee() {
        lenient()
            .when(appProjectAccess.isAgentVisible(otherProject))
            .thenReturn(false);
        lenient()
            .when(appProjectAccess.isProjectAccessible(otherProject))
            .thenReturn(false);
        stubApp(needs(Map.of(), Map.of("other", new AgentNeed(OTHER_PROJECT_UUID, OTHER_UUID, "Other"))));

        assertThat(appAgentFacade.getAppAgents(APP_ID)).containsExactly(
            new AppAgentDTO(
                "other", OTHER_PROJECT_UUID, null, OTHER_UUID, null, false, AppAgentAbilitiesDTO.hidden("Other")));
    }

    @Test
    void testAgentsThatAreNotSavedYet() {
        Project hiddenProject = stubProject(5L, UUID.randomUUID(), "Secret");
        UUID hiddenProjectUuid = UUID.fromString(hiddenProject.getUuid());

        lenient()
            .when(appProjectAccess.isAgentVisible(hiddenProject))
            .thenReturn(false);
        lenient()
            .when(appProjectAccess.isProjectAccessible(hiddenProject))
            .thenReturn(false);
        stubApp(AppNeeds.empty());

        Map<String, AgentNeed> agentNeeds = new LinkedHashMap<>();

        agentNeeds.put("helper", new AgentNeed(OWN_PROJECT_UUID, OWN_UUID, null));
        agentNeeds.put("other", new AgentNeed(OTHER_PROJECT_UUID, OTHER_UUID, null));
        agentNeeds.put("secret", new AgentNeed(hiddenProjectUuid, OTHER_UUID, null));

        assertThat(appAgentFacade.getAppAgents(APP_ID, agentNeeds)).containsExactly(
            new AppAgentDTO(
                "helper", OWN_PROJECT_UUID, "Shop", OWN_UUID, null, false, abilities(Source.DRAFT, "draftTool")),
            new AppAgentDTO(
                "other", OTHER_PROJECT_UUID, "Support", OTHER_UUID, null, false,
                abilities(Source.PUBLISHED, "publishedTool")),
            new AppAgentDTO(
                "secret", hiddenProjectUuid, null, OTHER_UUID, null, false, AppAgentAbilitiesDTO.hidden(null)));
    }

    @Test
    void testWorkflowOfAnotherProjectIsNoAgent() {
        String workflowUuid = "0b0f3a3e-0000-4000-8000-000000000009";

        lenient()
            .when(projectWorkflowService.getLastProjectWorkflow(OTHER_PROJECT_ID, workflowUuid))
            .thenReturn(new ProjectWorkflow(OTHER_PROJECT_ID, 2, "workflow", ProjectWorkflowType.WORKFLOW));
        lenient()
            .when(appAgentAbilitiesReader.fetchPublishedWorkflowId(otherProject, workflowUuid))
            .thenReturn(Optional.of("other-published"));
        stubApp(AppNeeds.empty());

        assertThat(
            appAgentFacade.getAppAgents(
                APP_ID, Map.of("other", new AgentNeed(OTHER_PROJECT_UUID, workflowUuid, "Other"))))
                    .extracting(AppAgentDTO::abilities)
                    .containsExactly(AppAgentAbilitiesDTO.unavailable("Other"));
    }

    @Test
    void testAgentUsedAsWorkflowIsListed() {
        lenient()
            .when(projectWorkflowService.getLastProjectWorkflow(OWN_PROJECT_ID, "0b0f3a3e-0000-4000-8000-000000000009"))
            .thenReturn(new ProjectWorkflow(OWN_PROJECT_ID, 2, "refund", ProjectWorkflowType.WORKFLOW));
        stubApp(needs(
            Map.of(
                "ask", new WorkflowNeed(OWN_PROJECT_UUID, OWN_UUID, null, null),
                "refund", new WorkflowNeed(OWN_PROJECT_UUID, "0b0f3a3e-0000-4000-8000-000000000009", null, null)),
            Map.of()));

        assertThat(appAgentFacade.getAppAgents(APP_ID)).containsExactly(
            new AppAgentDTO(
                "ask", OWN_PROJECT_UUID, "Shop", OWN_UUID, null, true, abilities(Source.DRAFT, "draftTool")));
    }

    @Test
    void testDeletedAgent() {
        lenient()
            .when(projectWorkflowService.fetchProjectWorkflow(OWN_PROJECT_ID, 2, OWN_UUID))
            .thenReturn(Optional.empty());
        stubApp(needs(Map.of(), Map.of("helper", new AgentNeed(OWN_PROJECT_UUID, OWN_UUID, "Helper"))));

        assertThat(appAgentFacade.getAppAgents(APP_ID))
            .extracting(AppAgentDTO::abilities)
            .containsExactly(AppAgentAbilitiesDTO.unavailable("Helper"));
    }

    @Test
    void testAgentOfAProjectThatIsGone() {
        lenient()
            .when(projectService.getProject(OTHER_PROJECT_UUID))
            .thenThrow(new IllegalArgumentException("Project not found"));
        stubApp(needs(Map.of(), Map.of("other", new AgentNeed(OTHER_PROJECT_UUID, OTHER_UUID, "Other"))));

        assertThat(appAgentFacade.getAppAgents(APP_ID)).containsExactly(
            new AppAgentDTO(
                "other", OTHER_PROJECT_UUID, null, OTHER_UUID, null, false,
                AppAgentAbilitiesDTO.unavailable("Other")));
    }

    @Test
    void testAgentOfAProjectOfAnotherWorkspace() {
        lenient()
            .when(otherProject.getWorkspaceId())
            .thenReturn(8L);
        stubApp(needs(Map.of(), Map.of("other", new AgentNeed(OTHER_PROJECT_UUID, OTHER_UUID, "Other"))));

        assertThat(appAgentFacade.getAppAgents(APP_ID)).containsExactly(
            new AppAgentDTO(
                "other", OTHER_PROJECT_UUID, null, OTHER_UUID, null, false,
                AppAgentAbilitiesDTO.unavailable("Other")));
    }

    @Test
    void testConfirmedAgentIsReadFromItsDeployment() {
        AgentNeed ownNeed = new AgentNeed(OWN_PROJECT_UUID, OWN_UUID, "Helper");
        AgentNeed otherNeed = new AgentNeed(OTHER_PROJECT_UUID, OTHER_UUID, "Other");

        stubLiveNeeds(needs(Map.of(), Map.of("helper", ownNeed, "other", otherNeed)));
        stubAgentRows(agentRow("helper", ownNeed, null), agentRow("other", otherNeed, OTHER_DEPLOYMENT_ID));
        stubResolved(OWN_DEPLOYMENT_ID, OWN_UUID, "own-deployed");
        stubResolved(OTHER_DEPLOYMENT_ID, OTHER_UUID, "other-deployed");

        assertThat(appAgentFacade.getAppInstanceAgents(APP_INSTANCE_ID)).containsExactlyInAnyOrder(
            new AppAgentDTO(
                "helper", OWN_PROJECT_UUID, "Shop", OWN_UUID, OWN_DEPLOYMENT_ID, false,
                abilities(Source.DEPLOYED, "deployedTool")),
            new AppAgentDTO(
                "other", OTHER_PROJECT_UUID, "Support", OTHER_UUID, OTHER_DEPLOYMENT_ID, false,
                abilities(Source.DEPLOYED, "deployedTool")));
    }

    @Test
    void testToolAddedLaterIsShown() {
        AgentNeed need = new AgentNeed(OWN_PROJECT_UUID, OWN_UUID, "Helper");

        stubLiveNeeds(needs(Map.of(), Map.of("helper", need)));
        stubAgentRows(agentRow("helper", need, null));
        stubResolved(OWN_DEPLOYMENT_ID, OWN_UUID, "own-deployed");

        assertThat(getToolNames()).containsExactly("deployedTool");

        stubAbilities("own-deployed-again", Source.DEPLOYED, "laterTool");
        stubResolved(OWN_DEPLOYMENT_ID, OWN_UUID, "own-deployed-again");

        assertThat(getToolNames()).containsExactly("laterTool");
    }

    @Test
    void testConfirmedAgentWhoseDeploymentDoesNotRunIt() {
        AgentNeed need = new AgentNeed(OTHER_PROJECT_UUID, OTHER_UUID, "Other");

        stubLiveNeeds(needs(Map.of(), Map.of("other", need)));
        stubAgentRows(agentRow("other", need, OTHER_DEPLOYMENT_ID));

        assertThat(appAgentFacade.getAppInstanceAgents(APP_INSTANCE_ID))
            .extracting(AppAgentDTO::projectDeploymentId, AppAgentDTO::abilities)
            .containsExactly(tuple(OTHER_DEPLOYMENT_ID, AppAgentAbilitiesDTO.unavailable("Other")));
    }

    @Test
    void testAgentThatIsNotConfirmed() {
        AgentNeed need = new AgentNeed(OTHER_PROJECT_UUID, OTHER_UUID, "Other");
        AppNeeds needs = needs(Map.of(), Map.of("other", need));

        stubLiveNeeds(needs, needs);

        assertThat(appAgentFacade.getAppInstanceAgents(APP_INSTANCE_ID)).containsExactly(
            new AppAgentDTO(
                "other", OTHER_PROJECT_UUID, "Support", OTHER_UUID, null, false,
                abilities(Source.PUBLISHED, "publishedTool")));
    }

    @Test
    void testOwnAgentThatIsNotConfirmedIsReadFromTheLiveVersion() {
        stubLiveNeeds(needs(Map.of(), Map.of("helper", new AgentNeed(OWN_PROJECT_UUID, OWN_UUID, "Helper"))));
        stubOwnAgentOfTheVersion();

        assertThat(getToolNames()).containsExactly("deleteRows");
    }

    @Test
    void testOwnAgentOfAVersionIsReadFromThatVersion() {
        stubVersionNeeds(needs(Map.of(), Map.of("helper", new AgentNeed(OWN_PROJECT_UUID, OWN_UUID, "Helper"))));
        stubOwnAgentOfTheVersion();

        assertThat(
            appAgentFacade.getAppInstanceAgents(APP_INSTANCE_ID, PROJECT_VERSION, AppNeedChoices.empty()))
                .containsExactly(
                    new AppAgentDTO(
                        "helper", OWN_PROJECT_UUID, "Shop", OWN_UUID, null, false,
                        abilities(Source.PUBLISHED, "deleteRows")));

        verifyNoInteractions(appLiveVersions);
        verify(appService, never()).getApp(anyLong());
    }

    @Test
    void testOwnAgentThatTheVersionDoesNotHave() {
        stubVersionNeeds(needs(Map.of(), Map.of("helper", new AgentNeed(OWN_PROJECT_UUID, OWN_UUID, "Helper"))));

        assertThat(
            appAgentFacade.getAppInstanceAgents(APP_INSTANCE_ID, PROJECT_VERSION, AppNeedChoices.empty()))
                .extracting(AppAgentDTO::abilities)
                .containsExactly(AppAgentAbilitiesDTO.unavailable("Helper"));
    }

    @Test
    void testAgentOfAnotherProjectIsReadFromTheChosenDeployment() {
        stubVersionNeeds(
            needs(
                Map.of("ask", new WorkflowNeed(OTHER_PROJECT_UUID, OTHER_UUID, null, null)),
                Map.of("other", new AgentNeed(OTHER_PROJECT_UUID, OTHER_UUID, "Other"))));
        stubAbilities("other-deployed-again", Source.DEPLOYED, "otherTool");
        stubResolved(OTHER_DEPLOYMENT_ID, OTHER_UUID, "other-deployed");
        stubResolved(12L, OTHER_UUID, "other-deployed-again");

        assertThat(
            appAgentFacade.getAppInstanceAgents(
                APP_INSTANCE_ID, PROJECT_VERSION,
                new AppNeedChoices(
                    Map.of(), Map.of(), Map.of("ask", OTHER_DEPLOYMENT_ID), Map.of(), Map.of("other", 12L))))
                        .containsExactlyInAnyOrder(
                            new AppAgentDTO(
                                "ask", OTHER_PROJECT_UUID, "Support", OTHER_UUID, OTHER_DEPLOYMENT_ID, true,
                                abilities(Source.DEPLOYED, "deployedTool")),
                            new AppAgentDTO(
                                "other", OTHER_PROJECT_UUID, "Support", OTHER_UUID, 12L, false,
                                abilities(Source.DEPLOYED, "otherTool")));
    }

    @Test
    void testAgentOfAnotherProjectWithoutAChosenDeploymentIsReadAsPublished() {
        stubVersionNeeds(needs(Map.of(), Map.of("other", new AgentNeed(OTHER_PROJECT_UUID, OTHER_UUID, "Other"))));

        assertThat(
            appAgentFacade.getAppInstanceAgents(APP_INSTANCE_ID, PROJECT_VERSION, AppNeedChoices.empty()))
                .extracting(AppAgentDTO::projectDeploymentId, AppAgentDTO::abilities)
                .containsExactly(tuple(null, abilities(Source.PUBLISHED, "publishedTool")));
    }

    @Test
    void testChosenDeploymentThatDoesNotRunTheAgent() {
        stubVersionNeeds(needs(Map.of(), Map.of("other", new AgentNeed(OTHER_PROJECT_UUID, OTHER_UUID, "Other"))));

        assertThat(
            appAgentFacade.getAppInstanceAgents(
                APP_INSTANCE_ID, PROJECT_VERSION,
                new AppNeedChoices(Map.of(), Map.of(), Map.of(), Map.of(), Map.of("other", 99L))))
                    .extracting(AppAgentDTO::abilities)
                    .containsExactly(AppAgentAbilitiesDTO.unavailable("Other"));
    }

    @Test
    void testAgentOfTheChosenDeploymentIsHiddenWithoutAgentView() {
        lenient()
            .when(appProjectAccess.isAgentVisible(otherProject))
            .thenReturn(false);
        stubVersionNeeds(needs(Map.of(), Map.of("other", new AgentNeed(OTHER_PROJECT_UUID, OTHER_UUID, "Other"))));
        stubResolved(12L, OTHER_UUID, "other-deployed");

        assertThat(
            appAgentFacade.getAppInstanceAgents(
                APP_INSTANCE_ID, PROJECT_VERSION,
                new AppNeedChoices(Map.of(), Map.of(), Map.of(), Map.of(), Map.of("other", 12L))))
                    .extracting(AppAgentDTO::abilities)
                    .containsExactly(AppAgentAbilitiesDTO.hidden("Other"));

        verifyNoInteractions(appAgentAbilitiesReader, appAgentResolver);
    }

    @Test
    void testVersionThatIsNotOneOfTheApp() {
        assertThatThrownBy(
            () -> appAgentFacade.getAppInstanceAgents(APP_INSTANCE_ID, 99, AppNeedChoices.empty()))
                .isInstanceOf(ConfigurationException.class)
                .hasMessage("Project version 99 has no version of the app");
    }

    @Test
    void testConfirmedAgentUsedAsWorkflow() {
        WorkflowNeed need = new WorkflowNeed(OTHER_PROJECT_UUID, OTHER_UUID, null, null);
        AppWorkflow appWorkflow = new AppWorkflow();

        appWorkflow.setNeed(JsonUtils.write(need), AppNeedRules.hash(need));
        appWorkflow.setProjectDeploymentId(OTHER_DEPLOYMENT_ID);
        appWorkflow.setWorkflowKey("ask");

        lenient()
            .when(appWorkflowService.getConfirmedRows(APP_INSTANCE_ID))
            .thenReturn(List.of(appWorkflow));
        stubLiveNeeds(needs(Map.of("ask", need), Map.of()));
        stubResolved(OTHER_DEPLOYMENT_ID, OTHER_UUID, "other-deployed");

        assertThat(appAgentFacade.getAppInstanceAgents(APP_INSTANCE_ID)).containsExactly(
            new AppAgentDTO(
                "ask", OTHER_PROJECT_UUID, "Support", OTHER_UUID, OTHER_DEPLOYMENT_ID, true,
                abilities(Source.DEPLOYED, "deployedTool")));
    }

    @Test
    void testPreviewShowsTheAcceptedNeedsAndItsOwnDeployment() {
        AgentNeed need = new AgentNeed(OWN_PROJECT_UUID, OWN_UUID, "Helper");
        App app = mock(App.class);

        appInstance = mock(AppInstance.class);

        lenient()
            .when(app.getAcceptedNeeds())
            .thenReturn(needs(Map.of(), Map.of("helper", need)));
        lenient()
            .when(appService.getApp(APP_ID))
            .thenReturn(app);
        lenient()
            .when(appInstance.isPreview())
            .thenReturn(true);
        lenient()
            .when(appInstance.getAppId())
            .thenReturn(APP_ID);
        lenient()
            .when(appInstance.getEnvironment())
            .thenReturn(Environment.PRODUCTION);
        lenient()
            .when(appInstance.getProjectUuid())
            .thenReturn(OWN_PROJECT_UUID.toString());
        lenient()
            .when(appInstance.getWorkflowProjectDeploymentId())
            .thenReturn(null, OWN_DEPLOYMENT_ID);
        lenient()
            .when(appInstance.getWorkspaceId())
            .thenReturn(WORKSPACE_ID);
        lenient()
            .when(appInstanceService.getAppInstance(APP_INSTANCE_ID))
            .thenReturn(appInstance);
        stubAgentRows(agentRow("helper", need, null));
        stubResolved(OWN_DEPLOYMENT_ID, OWN_UUID, "own-deployed");

        assertThat(getToolNames()).containsExactly("draftTool");
        assertThat(getToolNames()).containsExactly("deployedTool");
    }

    @Test
    void testBindableAgents() {
        Project hiddenProject = stubProject(5L, UUID.randomUUID(), "Secret");

        lenient()
            .when(appProjectAccess.isAgentVisible(hiddenProject))
            .thenReturn(false);
        lenient()
            .when(appCallableWorkflowResolver.getBindableWorkflows(WORKSPACE_ID, Environment.PRODUCTION))
            .thenReturn(
                List.of(
                    bindable(11L, "Support live", otherProject, OTHER_UUID, "Other", true),
                    bindable(12L, "Secret live", hiddenProject, "hidden-uuid", "Hidden", true),
                    bindable(11L, "Support live", otherProject, "workflow-uuid", "Refund", false)));

        assertThat(appAgentFacade.getBindableAgents(APP_INSTANCE_ID)).containsExactly(
            new AppBindableAgentDTO(
                11L, "Support live", OTHER_PROJECT_ID, OTHER_PROJECT_UUID.toString(), "Support", OTHER_UUID,
                "Other"));

        verifyNoInteractions(appAgentAbilitiesReader);
    }

    @Test
    void testWorkspaceAgents() {
        Project hiddenProject = stubProject(5L, UUID.randomUUID(), "Secret");

        lenient()
            .when(appProjectAccess.isAgentVisible(hiddenProject))
            .thenReturn(false);
        stubWorkspaceAgents(hiddenProject);

        assertThat(appAgentFacade.getWorkspaceAgents(WORKSPACE_ID, null)).containsExactly(
            new AppBindableAgentDTO(
                null, null, OWN_PROJECT_ID, OWN_PROJECT_UUID.toString(), "Shop", OWN_UUID, "Helper"),
            new AppBindableAgentDTO(
                null, null, OTHER_PROJECT_ID, OTHER_PROJECT_UUID.toString(), "Support", OTHER_UUID, "Other"));

        verifyNoInteractions(appAgentAbilitiesReader, appCallableWorkflowResolver);
    }

    @Test
    void testWorkspaceAgentsOfOneProject() {
        stubWorkspaceAgents(stubProject(5L, UUID.randomUUID(), "Open"));

        assertThat(appAgentFacade.getWorkspaceAgents(WORKSPACE_ID, OWN_PROJECT_ID))
            .extracting(AppBindableAgentDTO::label)
            .containsExactly("Helper");
    }

    @Test
    void testWorkspaceAgentDeployments() {
        Project hiddenProject = stubProject(5L, UUID.randomUUID(), "Secret");

        lenient()
            .when(appProjectAccess.isAgentVisible(hiddenProject))
            .thenReturn(false);
        stubWorkspaceAgents(hiddenProject);
        lenient()
            .when(appCallableWorkflowResolver.getBindableWorkflows(WORKSPACE_ID, Environment.DEVELOPMENT))
            .thenReturn(
                List.of(
                    bindable(11L, "Support dev", otherProject, OTHER_UUID, "Other", true),
                    bindable(12L, "Support test", otherProject, OTHER_UUID, "Other", true),
                    bindable(13L, "Secret dev", hiddenProject, "hidden-uuid", "Hidden", true)));

        assertThat(appAgentFacade.getWorkspaceAgentDeployments(WORKSPACE_ID, null))
            .extracting(AppBindableAgentDTO::label, AppBindableAgentDTO::projectDeploymentId)
            .containsExactly(tuple("Helper", null), tuple("Other", 11L), tuple("Other", 12L));
        assertThat(appAgentFacade.getWorkspaceAgentDeployments(WORKSPACE_ID, OWN_PROJECT_ID))
            .extracting(AppBindableAgentDTO::label, AppBindableAgentDTO::projectDeploymentId)
            .containsExactly(tuple("Helper", null));

        verifyNoInteractions(appAgentAbilitiesReader);
    }

    private static AppAgentAbilitiesDTO abilities(Source source, String toolName) {
        return new AppAgentAbilitiesDTO(
            State.AVAILABLE, source, "Current title", true, false, false, true,
            List.of(
                new Tool(
                    Kind.TOOL, toolName, "slack", toolName, Approval.NONE, Block.NEVER, null, 0, State.AVAILABLE)));
    }

    private static AppAgent agentRow(String key, AgentNeed need, @Nullable Long projectDeploymentId) {
        AppAgent appAgent = new AppAgent();

        appAgent.setAgentKey(key);
        appAgent.setNeed(JsonUtils.write(need), AppNeedRules.hash(need));
        appAgent.setProjectDeploymentId(projectDeploymentId);

        return appAgent;
    }

    private static AppVersion appVersion(AppNeeds needs) {
        AppVersion appVersion = mock(AppVersion.class);

        lenient()
            .when(appVersion.getNeeds())
            .thenReturn(needs);
        lenient()
            .when(appVersion.getProjectVersion())
            .thenReturn(PROJECT_VERSION);

        return appVersion;
    }

    private static BindableWorkflow bindable(
        long projectDeploymentId, String projectDeploymentName, Project project, String workflowUuid, String label,
        boolean agent) {

        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setId(projectDeploymentId);
        projectDeployment.setName(projectDeploymentName);

        return new BindableWorkflow(
            projectDeployment, project, workflowUuid,
            new CallableWorkflow("wf", "trigger_1", label, null, null, null, Map.of()), agent);
    }

    private List<String> getToolNames() {
        return appAgentFacade.getAppInstanceAgents(APP_INSTANCE_ID)
            .stream()
            .map(AppAgentDTO::abilities)
            .map(AppAgentAbilitiesDTO::tools)
            .flatMap(List::stream)
            .map(Tool::name)
            .toList();
    }

    private static AppNeeds needs(Map<String, WorkflowNeed> workflows, Map<String, AgentNeed> agents) {
        return new AppNeeds(workflows, Map.of(), Map.of(), Map.of(), agents);
    }

    private void stubAbilities(String workflowId, Source source, String toolName) {
        lenient()
            .when(appAgentAbilitiesReader.read(eq(WORKSPACE_ID), eq(workflowId), eq(source), any()))
            .thenReturn(abilities(source, toolName));
    }

    private void stubAgentRows(AppAgent... appAgents) {
        lenient()
            .when(appAgentService.getConfirmedRows(APP_INSTANCE_ID))
            .thenReturn(List.of(appAgents));
    }

    private void stubAgentWorkflow(long projectId, String workflowUuid, String workflowId) {
        ProjectWorkflow projectWorkflow = new ProjectWorkflow(projectId, 2, workflowId, ProjectWorkflowType.AI_AGENT);

        lenient()
            .when(projectWorkflowService.fetchProjectWorkflow(projectId, 2, workflowUuid))
            .thenReturn(Optional.of(projectWorkflow));
        lenient()
            .when(projectWorkflowService.getLastProjectWorkflow(projectId, workflowUuid))
            .thenReturn(projectWorkflow);
    }

    private void stubOwnAgentOfTheVersion() {
        lenient()
            .when(projectWorkflowService.fetchProjectWorkflow(OWN_PROJECT_ID, PROJECT_VERSION, OWN_UUID))
            .thenReturn(
                Optional.of(
                    new ProjectWorkflow(
                        OWN_PROJECT_ID, PROJECT_VERSION, "own-version-5", ProjectWorkflowType.AI_AGENT)));
    }

    private void stubVersionNeeds(AppNeeds needs) {
        AppVersion appVersion = appVersion(needs);

        lenient()
            .when(appVersionService.fetchAppVersion(APP_ID, PROJECT_VERSION))
            .thenReturn(Optional.of(appVersion));
    }

    private void stubApp(AppNeeds needs) {
        App app = new App();

        app.setNeeds(needs);
        app.setProjectId(OWN_PROJECT_ID);
        app.setWorkspaceId(WORKSPACE_ID);

        lenient()
            .when(appService.getApp(APP_ID))
            .thenReturn(app);
    }

    private void stubLiveNeeds(AppNeeds... liveNeeds) {
        List<AppVersion> appVersions = List.of(liveNeeds)
            .stream()
            .map(AppAgentFacadeTest::appVersion)
            .toList();

        lenient()
            .when(appLiveVersions.getLiveAppVersions(appInstance))
            .thenReturn(appVersions);
    }

    private Project stubProject(long id, UUID uuid, String name) {
        Project project = mock(Project.class);

        lenient()
            .when(project.getId())
            .thenReturn(id);
        lenient()
            .when(project.getLastProjectVersion())
            .thenReturn(2);
        lenient()
            .when(project.getName())
            .thenReturn(name);
        lenient()
            .when(project.getUuid())
            .thenReturn(uuid.toString());
        lenient()
            .when(project.getWorkspaceId())
            .thenReturn(WORKSPACE_ID);
        lenient()
            .when(projectService.getProject(uuid))
            .thenReturn(project);
        lenient()
            .when(appProjectAccess.isAgentVisible(project))
            .thenReturn(true);
        lenient()
            .when(appProjectAccess.isProjectAccessible(project))
            .thenReturn(true);

        return project;
    }

    private void stubResolved(long projectDeploymentId, String workflowUuid, String workflowId) {
        lenient()
            .when(
                appAgentResolver.resolve(
                    eq(WORKSPACE_ID), eq(Environment.PRODUCTION), eq(projectDeploymentId),
                    argThat(
                        need -> need != null && workflowUuid.equals(need.workflowUuid()))))
            .thenReturn(
                Optional.of(new ResolvedAgent(projectDeploymentId, workflowId, "trigger_1", "Helper", Map.of())));
    }

    private void stubWorkspaceAgents(Project thirdProject) {
        AiAgent ownAgent = aiAgent(1L, OWN_UUID, "Helper");
        AiAgent otherAgent = aiAgent(2L, OTHER_UUID, "Other");
        AiAgent thirdAgent = aiAgent(3L, "0b0f3a3e-0000-4000-8000-000000000003", "Third");
        List<AiAgent> aiAgents = List.of(ownAgent, otherAgent, thirdAgent);

        lenient()
            .when(aiAgentService.getAgents(WORKSPACE_ID))
            .thenReturn(aiAgents);
        lenient()
            .when(aiAgentService.getProjectIds(aiAgents))
            .thenReturn(Map.of(1L, OWN_PROJECT_ID, 2L, OTHER_PROJECT_ID, 3L, 5L));
        lenient()
            .when(projectService.getProjects(any()))
            .thenReturn(List.of(ownProject, otherProject, thirdProject));
    }

    private static AiAgent aiAgent(long id, String workflowUuid, String title) {
        AiAgent aiAgent = new AiAgent(id);

        aiAgent.setProjectWorkflowUuid(UUID.fromString(workflowUuid));
        aiAgent.setTitle(title);

        return aiAgent;
    }
}
