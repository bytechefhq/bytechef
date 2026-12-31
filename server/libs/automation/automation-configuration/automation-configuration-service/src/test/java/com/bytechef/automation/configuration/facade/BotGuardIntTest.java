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

package com.bytechef.automation.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.config.ProjectIntTestConfiguration;
import com.bytechef.automation.configuration.config.ProjectIntTestConfigurationSharedMocks;
import com.bytechef.automation.configuration.config.TestOwnerContributors;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflowConnection;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.automation.configuration.dto.ProjectDeploymentWorkflowDTO;
import com.bytechef.automation.configuration.exception.ProjectDeploymentErrorType;
import com.bytechef.automation.configuration.ownership.ProjectDeploymentOwner;
import com.bytechef.automation.configuration.repository.ProjectDeploymentRepository;
import com.bytechef.automation.configuration.repository.ProjectDeploymentWorkflowRepository;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.ProjectWorkflowRepository;
import com.bytechef.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.automation.configuration.security.AutomationAuthorizationContext;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.util.ProjectDeploymentFacadeHelper;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.category.repository.CategoryRepository;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.configuration.domain.ComponentConnection;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.facade.ComponentConnectionFacade;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.discord.gateway.domain.DiscordBot;
import com.bytechef.platform.discord.gateway.domain.DiscordBots;
import com.bytechef.platform.discord.gateway.event.DiscordBotsChangedEvent;
import com.bytechef.platform.discord.gateway.facade.DiscordBotFacade;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.tag.repository.TagRepository;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.facade.TriggerLifecycleFacade;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = ProjectIntTestConfiguration.class,
    properties = {
        "bytechef.workflow.repository.jdbc.enabled=true"
    })
@Import({
    BotGuardIntTest.DiscordBotsChangedListener.class, PostgreSQLContainerConfiguration.class
})
@ProjectIntTestConfigurationSharedMocks
public class BotGuardIntTest {

    private static final String AGENT_IN_USE_MESSAGE =
        "The Microsoft Teams bot of this connection already serves agent 'A'. One bot serves one agent: register " +
            "another bot for this agent.";
    private static final String ANOTHER_IN_USE_MESSAGE =
        "The Microsoft Teams bot of this connection already serves another agent or workflow. One bot serves one " +
            "workflow or agent: register another bot for this one.";
    private static final String DISCORD_IN_USE_MESSAGE =
        "The Discord bot of this connection already serves agent 'A'. One bot serves one agent: register another bot " +
            "for this agent.";
    private static final String FIRST_BOT_TOKEN = "MTExMTExMTExMQ.first.secret";
    private static final String FIRST_BOT_TOKEN_AFTER_A_RESET = "MTExMTExMTExMQ.second.secret";
    private static final String NEW_MESSAGE_TYPE = "microsoftTeamsBot/v1/newMessage";
    private static final String SCHEDULE_TYPE = "schedule/v1/schedule";
    private static final String SECOND_BOT_TOKEN = "MjIyMjIyMjIyMg.first.secret";

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ComponentConnectionFacade componentConnectionFacade;

    @Autowired
    private ComponentDefinitionService componentDefinitionService;

    @Autowired
    private ConnectionService connectionService;

    @MockitoBean
    private PermissionService permissionService;

    @Autowired
    private DiscordBotFacade discordBotFacade;

    @Autowired
    private DiscordBotsChangedListener discordBotsChangedListener;

    @Autowired
    private PlatformTransactionManager platformTransactionManager;

    @Autowired
    private PrincipalJobService principalJobService;

    @Autowired
    private ProjectDeploymentFacade projectDeploymentFacade;

    @Autowired
    private ProjectDeploymentRepository projectDeploymentRepository;

    @Autowired
    private ProjectDeploymentWorkflowRepository projectDeploymentWorkflowRepository;

    @Autowired
    private ProjectFacade projectFacade;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private ProjectWorkflowFacade projectWorkflowFacade;

    @Autowired
    private ProjectWorkflowRepository projectWorkflowRepository;

    @Autowired
    private ProjectWorkflowService projectWorkflowService;

    @Autowired
    private TagRepository tagRepository;

    @Autowired
    private TestOwnerContributors testOwnerContributors;

    @Autowired
    private TriggerDefinitionService triggerDefinitionService;

    @Autowired
    private TriggerLifecycleFacade triggerLifecycleFacade;

    @Autowired
    private WorkflowService workflowService;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    private final List<Connection> botConnections = new ArrayList<>();
    private final List<Connection> discordConnections = new ArrayList<>();
    private ProjectDeploymentFacadeHelper projectDeploymentFacadeHelper;
    private Workspace workspace;

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();

        testOwnerContributors.clear();

        projectDeploymentWorkflowRepository.deleteAll();
        projectWorkflowRepository.deleteAll();
        projectDeploymentRepository.deleteAll();
        projectRepository.deleteAll();
        workspaceRepository.deleteAll();
        categoryRepository.deleteAll();
        tagRepository.deleteAll();
    }

    @BeforeEach
    void beforeEach() {
        workspace = workspaceRepository.save(new Workspace("test"));

        projectDeploymentFacadeHelper = new ProjectDeploymentFacadeHelper(
            categoryRepository, projectFacade, projectRepository, projectDeploymentFacade, projectWorkflowFacade,
            projectWorkflowRepository);

        SecurityContextHolder.getContext()
            .setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(
                    "admin@localhost.com", null, List.of(new SimpleGrantedAuthority(AuthorityConstants.ADMIN))));

        botConnections.clear();
        discordConnections.clear();
        discordBotsChangedListener.clear();

        when(componentConnectionFacade.getComponentConnection(anyString(), anyString(), anyString()))
            .thenAnswer(invocation -> new ComponentConnection(
                invocation.getArgument(2), 1, invocation.getArgument(1), invocation.getArgument(2), false));
        when(componentDefinitionService.fetchComponentDefinition(anyString(), anyInt()))
            .thenReturn(Optional.of(mock(ComponentDefinition.class)));
        when(connectionService.getConnections("microsoftTeamsBot", 1, PlatformType.AUTOMATION))
            .thenAnswer(invocation -> List.copyOf(botConnections));
        when(connectionService.getConnections("discord", 1, PlatformType.AUTOMATION))
            .thenAnswer(invocation -> List.copyOf(discordConnections));
        when(permissionService.canUseConnectionInWorkflow(anyLong(), anyString(), any(Environment.class)))
            .thenReturn(true);
        when(permissionService.hasResourceScope(any(), anyString(), anyString())).thenReturn(true);
        when(permissionService.hasWorkspaceScopeForProject(anyLong(), anyString())).thenReturn(true);
        when(principalJobService.getJobIds(any(), any(), any(), any(), any(), any(), anyBoolean(), anyInt()))
            .thenReturn(Page.empty());
        when(triggerDefinitionService.getTriggerDefinition(anyString(), anyInt(), anyString()))
            .thenThrow(new IllegalArgumentException("Trigger definition not found"));

        addBotConnection(7, "app-1", Environment.DEVELOPMENT);
        addBotConnection(8, "app-2", Environment.DEVELOPMENT);
        addDiscordConnection(21, FIRST_BOT_TOKEN, Environment.DEVELOPMENT);
        addDiscordConnection(22, SECOND_BOT_TOKEN, Environment.DEVELOPMENT);
    }

    @Test
    void testSecondAgentOnTheSameDiscordBotIsRefused() {
        deployDiscordAgent("A", 21);

        assertDiscordRefused(() -> deployDiscordAgent("B", 21));
        assertThatCode(() -> deployDiscordAgent("B", 22)).doesNotThrowAnyException();
    }

    @Test
    void testAnotherConnectionWithTheTokenOfTheSameDiscordBotIsRefused() {
        addDiscordConnection(23, FIRST_BOT_TOKEN_AFTER_A_RESET, Environment.DEVELOPMENT);

        deployDiscordAgent("A", 21);

        assertDiscordRefused(() -> deployDiscordAgent("B", 23));
    }

    @Test
    void testTheSameDiscordBotInAnotherEnvironmentIsRefused() {
        addDiscordConnection(23, FIRST_BOT_TOKEN, Environment.PRODUCTION);

        Deployment deployment = deployDiscordAgent("A", 21);

        assertDiscordRefused(
            () -> createDeployment(
                deployment.projectId(), 1, connections(DiscordBot.TRIGGER_TYPE, 23), Environment.PRODUCTION, true));
    }

    @Test
    void testDiscordAndTeamsBotsNeverClash() {
        addBotConnection(9, "1111111111", Environment.DEVELOPMENT);

        deployDiscordAgent("A", 21);

        assertThatCode(() -> deployAgent("B", 9)).doesNotThrowAnyException();
    }

    @Test
    void testAPublishedDiscordAgentIsListedUntilItIsDisabled() {
        Deployment deployment = deployDiscordAgent("A", 21);

        assertDiscordRefused(() -> deployDiscordAgent("B", 21));

        ProjectWorkflow projectWorkflow = projectWorkflowRepository
            .findAllByProjectIdAndProjectVersion(deployment.projectId(), 1)
            .getFirst();

        String workflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, deployment.id(), projectWorkflow.getUuidAsString(), "trigger_1")
            .toString();

        assertThat(discordBotFacade.getDiscordBots())
            .isEqualTo(
                new DiscordBots(
                    List.of(new DiscordBot("public", "1111111111", workflowExecutionId, 21, null, true)), Set.of()));

        projectDeploymentFacade.enableProjectDeployment(deployment.id(), false);

        assertThat(discordBotFacade.getDiscordBots()).isEqualTo(new DiscordBots(List.of(), Set.of()));
    }

    @Test
    void testChangingADiscordAgentPublishesTheEvent() {
        Deployment deployment = deployDiscordAgent("A", 21);

        assertThat(discordBotsChangedListener.getAndClearCount()).isPositive();

        updateDeployment(deployment, 1, true, connections(DiscordBot.TRIGGER_TYPE, 22));

        assertThat(discordBotsChangedListener.getAndClearCount()).isPositive();

        projectDeploymentFacade.enableProjectDeployment(deployment.id(), false);

        assertThat(discordBotsChangedListener.getAndClearCount()).isPositive();
    }

    @Test
    void testOtherTriggersAndRolledBackChangesPublishNoEvent() {
        deployAgent("A", 7);

        Deployment deployment = deploy(
            "B", ProjectWorkflowType.AI_AGENT, DiscordBot.TRIGGER_TYPE, 21, Environment.DEVELOPMENT, false);

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            projectDeploymentFacade.enableProjectDeployment(deployment.id(), true);

            transactionStatus.setRollbackOnly();
        });

        assertThat(discordBotsChangedListener.getAndClearCount()).isZero();
    }

    @Test
    void testSecondAgentOnTheSameBotIsRefused() {
        deployAgent("A", 7);

        assertRefused(() -> deployAgent("B", 7), AGENT_IN_USE_MESSAGE);
    }

    @Test
    void testRepublishingTheSameAgentIsAllowed() {
        Deployment deployment = deployAgent("A", 7);

        projectFacade.publishProject(deployment.projectId(), "Second version", false);

        assertThatCode(() -> updateDeployment(deployment, 2, true, deployment.connections()))
            .doesNotThrowAnyException();
        assertThatCode(() -> projectDeploymentFacade.enableProjectDeployment(deployment.id(), true))
            .doesNotThrowAnyException();
        assertThatCode(
            () -> projectDeploymentFacade.enableProjectDeploymentWorkflow(
                deployment.id(), getWorkflowId(deployment.projectId(), 2), true))
                    .doesNotThrowAnyException();
    }

    @Test
    void testAgentWhoseProjectIsNoLongerPublishedDoesNotBlock() {
        Deployment deployment = deployAgent("A", 7);

        projectDeploymentFacade.deleteProjectDeployment(deployment.id());

        assertThatCode(() -> deployAgent("B", 7)).doesNotThrowAnyException();
    }

    @Test
    void testOtherChannelTypesAreUnaffected() {
        addConnection(9, "slack", Map.of("clientId", "app-1"), Environment.DEVELOPMENT);

        deploy("A", ProjectWorkflowType.AI_AGENT, "slack/v1/newMessage", 9, Environment.DEVELOPMENT, true);

        assertThatCode(
            () -> deploy("B", ProjectWorkflowType.AI_AGENT, "slack/v1/newMessage", 9, Environment.DEVELOPMENT, true))
                .doesNotThrowAnyException();

        verify(connectionService, never()).getConnections(anyString(), anyInt(), any());
    }

    @Test
    void testWorkflowTriggerOnABotUsedByAnAgentIsRefused() {
        deployAgent("A", 7);

        assertRefused(() -> deployWorkflow("X", 7), inUseMessage("agent 'A'"));
    }

    @Test
    void testWorkflowTriggerOnABotUsedByAnotherWorkflowIsRefused() {
        deployWorkflow("X", 7);

        assertRefused(() -> deployWorkflow("Y", 7), inUseMessage("workflow 'X'"));
    }

    @Test
    void testAgentOnABotUsedByAWorkflowTriggerIsRefused() {
        deployWorkflow("X", 7);

        assertRefused(() -> deployAgent("B", 7), inUseMessage("workflow 'X'"));
    }

    @Test
    void testAnotherBotIsAllowed() {
        deployAgent("A", 7);

        assertThatCode(() -> deployAgent("B", 8)).doesNotThrowAnyException();
    }

    @Test
    void testAnotherConnectionOfTheSameAppIsRefused() {
        addBotConnection(9, " APP-1 ", Environment.DEVELOPMENT);

        deployAgent("A", 7);

        assertRefused(() -> deployAgent("B", 9), AGENT_IN_USE_MESSAGE);
    }

    @Test
    void testTheSameProjectInAnotherEnvironmentIsRefused() {
        addBotConnection(9, "app-1", Environment.PRODUCTION);

        Deployment deployment = deployWorkflow("X", 7);

        assertRefused(
            () -> createDeployment(
                deployment.projectId(), 1, connections(NEW_MESSAGE_TYPE, 9), Environment.PRODUCTION, true),
            inUseMessage("workflow 'X'"));
    }

    @Test
    void testConnectionWithoutAnAppIdIsComparedByItsId() {
        addBotConnection(9, " ", Environment.DEVELOPMENT);
        addBotConnection(10, null, Environment.DEVELOPMENT);

        deployAgent("A", 9);

        assertThatCode(() -> deployAgent("B", 10)).doesNotThrowAnyException();
        assertRefused(() -> deployAgent("C", 9), AGENT_IN_USE_MESSAGE);
    }

    @Test
    void testOneUnreadableConnectionDoesNotHideTheOthers() {
        Connection unreadableConnection = mock(Connection.class);

        when(unreadableConnection.getId()).thenReturn(11L);
        when(unreadableConnection.getParameters()).thenThrow(new IllegalStateException("Unreadable"));

        botConnections.addFirst(unreadableConnection);

        addBotConnection(9, "app-1", Environment.DEVELOPMENT);

        deployAgent("A", 7);

        assertRefused(() -> deployAgent("B", 9), AGENT_IN_USE_MESSAGE);
    }

    @Test
    void testUnreadableConnectionsAreComparedByTheirIds() {
        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        when(connectionService.getConnections("microsoftTeamsBot", 1, PlatformType.AUTOMATION))
            .thenAnswer(invocation -> transactionTemplate.execute(transactionStatus -> {
                throw new IllegalStateException("Unreadable");
            }));

        assertThatCode(() -> deployAgent("A", 7)).doesNotThrowAnyException();
        assertThatCode(() -> deployAgent("B", 8)).doesNotThrowAnyException();
        assertRefused(() -> deployAgent("C", 7), AGENT_IN_USE_MESSAGE);
    }

    @Test
    void testADisabledDeploymentDoesNotBlockAndIsCheckedWhenItIsEnabled() {
        Deployment firstDeployment = deploy(
            "A", ProjectWorkflowType.AI_AGENT, NEW_MESSAGE_TYPE, 7, Environment.DEVELOPMENT, false);

        Deployment secondDeployment = deployAgent("B", 7);

        assertRefused(
            () -> projectDeploymentFacade.enableProjectDeployment(firstDeployment.id(), true),
            AGENT_IN_USE_MESSAGE.replace("'A'", "'B'"));

        projectDeploymentFacade.enableProjectDeployment(secondDeployment.id(), false);

        assertThatCode(() -> projectDeploymentFacade.enableProjectDeployment(firstDeployment.id(), true))
            .doesNotThrowAnyException();
    }

    @Test
    void testADisabledWorkflowDoesNotBlockAndIsCheckedWhenItIsEnabled() {
        Deployment deployment = deployWorkflow("X", 7);

        String workflowId = getWorkflowId(deployment.projectId(), 1);

        projectDeploymentFacade.enableProjectDeploymentWorkflow(deployment.id(), workflowId, false);

        deployWorkflow("Y", 7);

        assertRefused(
            () -> projectDeploymentFacade.enableProjectDeploymentWorkflow(deployment.id(), workflowId, true),
            inUseMessage("workflow 'Y'"));
    }

    @Test
    void testADisabledDeploymentCanBeSavedWithABotInUse() {
        deployAgent("A", 7);

        Deployment deployment = deploy(
            "B", ProjectWorkflowType.AI_AGENT, NEW_MESSAGE_TYPE, 7, Environment.DEVELOPMENT, false);

        ProjectDeploymentWorkflow projectDeploymentWorkflow = getProjectDeploymentWorkflow(deployment.id());

        assertThatCode(() -> projectDeploymentFacade.updateProjectDeploymentWorkflow(projectDeploymentWorkflow))
            .doesNotThrowAnyException();
        assertThatCode(
            () -> projectDeploymentFacade.enableProjectDeploymentWorkflow(
                deployment.id(), projectDeploymentWorkflow.getWorkflowId(), true))
                    .doesNotThrowAnyException();
    }

    @Test
    void testADisabledTriggerNeitherBlocksNorIsChecked() {
        String definition = """
            {
                "label": "X",
                "triggers": [{"name": "trigger_1", "type": "{type}", "disabled": true}],
                "tasks": []
            }""".replace("{type}", NEW_MESSAGE_TYPE);

        ProjectDTO projectDTO = createPublishedProject(ProjectWorkflowType.WORKFLOW, definition);

        createDeployment(
            projectDTO.id(), 1, connections(NEW_MESSAGE_TYPE, 7), Environment.DEVELOPMENT, true);

        verify(connectionService, never()).getConnections(anyString(), anyInt(), any());

        assertThatCode(() -> deployWorkflow("Y", 7)).doesNotThrowAnyException();
    }

    @Test
    void testReplacedConnectionIsCheckedBeforeAnyTriggerChanges() {
        deployAgent("A", 7);

        Deployment deployment = deployAgent("B", 8);

        reset(triggerLifecycleFacade);

        ProjectDeploymentWorkflow projectDeploymentWorkflow = getProjectDeploymentWorkflow(deployment.id());

        projectDeploymentWorkflow.setConnections(connections(NEW_MESSAGE_TYPE, 7));

        assertRefused(
            () -> projectDeploymentFacade.updateProjectDeploymentWorkflow(projectDeploymentWorkflow),
            AGENT_IN_USE_MESSAGE);
        assertRefused(
            () -> updateDeployment(deployment, 1, true, connections(NEW_MESSAGE_TYPE, 7)), AGENT_IN_USE_MESSAGE);

        verify(triggerLifecycleFacade, never()).executeTriggerDisable(any(), any(), any(), any(), any());
        verify(triggerLifecycleFacade, never()).executeTriggerEnable(
            any(), any(), any(), any(), any(), any(), anyLong());

        ProjectDeploymentWorkflow storedProjectDeploymentWorkflow = getProjectDeploymentWorkflow(deployment.id());

        assertThat(storedProjectDeploymentWorkflow.getConnections())
            .containsExactlyElementsOf(connections(NEW_MESSAGE_TYPE, 8));
    }

    @Test
    void testReplacedConnectionOfTheSameBotIsAllowedAndFreesTheOldBot() {
        addBotConnection(9, "app-1", Environment.DEVELOPMENT);

        Deployment deployment = deployAgent("A", 7);

        assertThatCode(() -> updateDeployment(deployment, 1, true, connections(NEW_MESSAGE_TYPE, 9)))
            .doesNotThrowAnyException();
        assertThatCode(() -> updateDeployment(deployment, 1, true, connections(NEW_MESSAGE_TYPE, 8)))
            .doesNotThrowAnyException();
        assertThatCode(() -> deployAgent("B", 7)).doesNotThrowAnyException();
    }

    @Test
    void testTwoWorkflowsOfOneDeploymentAreRefused() {
        ProjectDTO projectDTO = createPublishedProject(
            ProjectWorkflowType.WORKFLOW, definition("X", NEW_MESSAGE_TYPE), definition("Y", NEW_MESSAGE_TYPE));

        assertThatThrownBy(
            () -> createDeployment(
                projectDTO.id(), 1, connections(NEW_MESSAGE_TYPE, 7), Environment.DEVELOPMENT, true))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessageMatching(
                        "The Microsoft Teams bot of this connection already serves workflow '[XY]'\\. .*");

        long projectDeploymentId = createDeployment(
            projectDTO.id(), 1, connections(NEW_MESSAGE_TYPE, 7), Environment.DEVELOPMENT, false);

        assertThatThrownBy(() -> projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true))
            .isInstanceOf(ConfigurationException.class);

        projectDeploymentFacade.enableProjectDeploymentWorkflow(
            projectDeploymentId, getWorkflowId(projectDTO.id(), 1, "Y"), false);
        projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true);

        assertRefused(
            () -> projectDeploymentFacade.enableProjectDeploymentWorkflow(
                projectDeploymentId, getWorkflowId(projectDTO.id(), 1, "Y"), true),
            inUseMessage("workflow 'X'"));
    }

    @Test
    void testTheBotCanMoveToAnotherWorkflowInANewVersion() {
        ProjectDTO projectDTO = createPublishedProject(
            ProjectWorkflowType.WORKFLOW, definition("X", NEW_MESSAGE_TYPE), definition("Y", SCHEDULE_TYPE));

        String firstWorkflowId = getWorkflowId(projectDTO.id(), 1, "X");
        String secondWorkflowId = getWorkflowId(projectDTO.id(), 1, "Y");

        long projectDeploymentId = projectDeploymentFacade.createProjectDeployment(
            deploymentBuilder(projectDTO.id(), 1, Environment.DEVELOPMENT, true)
                .projectDeploymentWorkflows(
                    List.of(
                        workflowDTO(firstWorkflowId, connections(NEW_MESSAGE_TYPE, 7)),
                        workflowDTO(secondWorkflowId, List.of())))
                .build());

        projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true);

        updateDraftWorkflow(projectDTO.id(), "X", definition("X", SCHEDULE_TYPE));
        updateDraftWorkflow(projectDTO.id(), "Y", definition("Y", NEW_MESSAGE_TYPE));

        projectFacade.publishProject(projectDTO.id(), "Second version", false);

        ProjectDeploymentDTO projectDeploymentDTO = projectDeploymentFacade.getProjectDeployment(projectDeploymentId);

        assertThatCode(
            () -> projectDeploymentFacade.updateProjectDeployment(
                deploymentBuilder(projectDTO.id(), 2, Environment.DEVELOPMENT, true)
                    .id(projectDeploymentId)
                    .version(projectDeploymentDTO.version())
                    .projectDeploymentWorkflows(
                        List.of(
                            workflowDTO(
                                getWorkflowId(projectDTO.id(), 2, "Y"), connections(NEW_MESSAGE_TYPE, 7)),
                            workflowDTO(getWorkflowId(projectDTO.id(), 2, "X"), List.of())))
                    .build()))
                        .doesNotThrowAnyException();
    }

    @Test
    void testNameIsHiddenWhenTheUserCannotSeeTheOther() {
        Deployment agentDeployment = deployAgent("A", 7);
        Deployment workflowDeployment = deployWorkflow("X", 8);

        when(permissionService.hasWorkspaceScopeForProject(agentDeployment.projectId(), "AGENT_VIEW"))
            .thenReturn(false);
        when(permissionService.hasWorkspaceScopeForProject(workflowDeployment.projectId(), "WORKFLOW_VIEW"))
            .thenReturn(false);

        assertRefused(() -> deployAgent("B", 7), ANOTHER_IN_USE_MESSAGE);
        assertRefused(() -> deployAgent("B", 8), ANOTHER_IN_USE_MESSAGE);
    }

    @Test
    void testNameIsHiddenWhenTheProjectBelongsToAConnectedUser() {
        Deployment deployment = deployWorkflow("X", 7);

        testOwnerContributors.addConnectedUserId(deployment.projectId());

        assertRefused(() -> deployWorkflow("Y", 7), ANOTHER_IN_USE_MESSAGE);
    }

    @Test
    void testNameIsHiddenWhenPermissionChecksAreSkipped() {
        deployWorkflow("X", 7);

        assertRefused(
            () -> AutomationAuthorizationContext.callSkippingChecks(() -> deployWorkflow("Y", 7)),
            ANOTHER_IN_USE_MESSAGE);
    }

    @Test
    void testDeploymentsWithoutATeamsAddressNeitherBlockNorAreChecked() {
        Deployment agentDeployment = deployAgent("A", 7);

        testOwnerContributors.addDeploymentId(ProjectDeploymentOwner.MCP_SERVER, agentDeployment.id());

        deployAgent("B", 7);

        assertThatCode(
            () -> projectDeploymentFacade.enableProjectDeploymentWorkflow(
                agentDeployment.id(), getWorkflowId(agentDeployment.projectId(), 1), true))
                    .doesNotThrowAnyException();
    }

    @Test
    void testOldTriggersAreRestoredWithoutACheck() {
        Deployment deployment = deployAgent("A", 7);

        projectFacade.publishProject(deployment.projectId(), "Second version", false);

        String firstWorkflowId = getWorkflowId(deployment.projectId(), 1);
        String secondWorkflowId = getWorkflowId(deployment.projectId(), 2);

        reset(triggerLifecycleFacade);

        doThrow(new IllegalStateException("Trigger registration failed"))
            .when(triggerLifecycleFacade)
            .executeTriggerEnable(eq(secondWorkflowId), any(), any(), any(), any(), any(), anyLong());

        assertThatThrownBy(() -> updateDeployment(deployment, 2, true, deployment.connections()))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("Trigger registration failed");

        verify(triggerLifecycleFacade).executeTriggerEnable(
            eq(firstWorkflowId), any(), any(), any(), any(), any(), anyLong());
    }

    private void addBotConnection(long connectionId, @Nullable String clientId, Environment environment) {
        Map<String, String> parameters = clientId == null ? Map.of() : Map.of("clientId", clientId);

        botConnections.add(addConnection(connectionId, "microsoftTeamsBot", parameters, environment));
    }

    private void addDiscordConnection(long connectionId, String token, Environment environment) {
        discordConnections.add(addConnection(connectionId, "discord", Map.of("token", token), environment));
    }

    private Connection addConnection(
        long connectionId, String componentName, Map<String, String> parameters, Environment environment) {

        Connection connection = new Connection();

        connection.setComponentName(componentName);
        connection.setEnvironmentId(environment.ordinal());
        connection.setId(connectionId);
        connection.setParameters(parameters);

        when(connectionService.getConnection(connectionId)).thenReturn(connection);

        return connection;
    }

    private static void assertRefused(ThrowingCallable throwingCallable, String message) {
        assertThatThrownBy(throwingCallable)
            .isInstanceOf(ConfigurationException.class)
            .hasMessage(message)
            .satisfies(throwable -> {
                ConfigurationException configurationException = (ConfigurationException) throwable;

                assertThat(configurationException.getErrorKey())
                    .isEqualTo(ProjectDeploymentErrorType.TEAMS_BOT_IN_USE.getErrorKey());
            });
    }

    private static void assertDiscordRefused(ThrowingCallable throwingCallable) {
        assertThatThrownBy(throwingCallable)
            .isInstanceOf(ConfigurationException.class)
            .hasMessage(DISCORD_IN_USE_MESSAGE)
            .satisfies(throwable -> {
                ConfigurationException configurationException = (ConfigurationException) throwable;

                assertThat(configurationException.getErrorKey())
                    .isEqualTo(ProjectDeploymentErrorType.DISCORD_BOT_IN_USE.getErrorKey());
            });
    }

    private static List<ProjectDeploymentWorkflowConnection> connections(String triggerType, long connectionId) {
        String componentName = triggerType.substring(0, triggerType.indexOf('/'));

        return List.of(new ProjectDeploymentWorkflowConnection(connectionId, componentName, "trigger_1"));
    }

    private long createDeployment(
        long projectId, int projectVersion, List<ProjectDeploymentWorkflowConnection> connections,
        Environment environment, boolean enabled) {

        List<ProjectDeploymentWorkflowDTO> projectDeploymentWorkflowDTOs = projectWorkflowRepository
            .findAllByProjectIdAndProjectVersion(projectId, projectVersion)
            .stream()
            .map(projectWorkflow -> workflowDTO(projectWorkflow.getWorkflowId(), connections))
            .toList();

        long projectDeploymentId = projectDeploymentFacade.createProjectDeployment(
            deploymentBuilder(projectId, projectVersion, environment, enabled)
                .projectDeploymentWorkflows(projectDeploymentWorkflowDTOs)
                .build());

        if (enabled) {
            projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, true);
        }

        return projectDeploymentId;
    }

    private ProjectDTO createPublishedProject(ProjectWorkflowType projectWorkflowType, String... definitions) {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        for (String definition : definitions) {
            Workflow workflow = workflowService.create(definition, Workflow.Format.JSON, Workflow.SourceType.JDBC);

            projectWorkflowService.addWorkflow(projectDTO.id(), 1, workflow.getId(), projectWorkflowType);
        }

        projectFacade.publishProject(projectDTO.id(), "Published for test", false);

        return projectDTO;
    }

    private static String definition(String label, String triggerType) {
        return """
            {
                "label": "{label}",
                "triggers": [{"name": "trigger_1", "type": "{type}"}],
                "tasks": []
            }"""
            .replace("{label}", label)
            .replace("{type}", triggerType);
    }

    private Deployment deploy(
        String label, ProjectWorkflowType projectWorkflowType, String triggerType, long connectionId,
        Environment environment, boolean enabled) {

        ProjectDTO projectDTO = createPublishedProject(projectWorkflowType, definition(label, triggerType));
        List<ProjectDeploymentWorkflowConnection> connections = connections(triggerType, connectionId);

        long projectDeploymentId = createDeployment(projectDTO.id(), 1, connections, environment, enabled);

        return new Deployment(projectDeploymentId, projectDTO.id(), connections);
    }

    private Deployment deployAgent(String label, long connectionId) {
        return deploy(
            label, ProjectWorkflowType.AI_AGENT, NEW_MESSAGE_TYPE, connectionId, Environment.DEVELOPMENT, true);
    }

    private Deployment deployDiscordAgent(String label, long connectionId) {
        return deploy(
            label, ProjectWorkflowType.AI_AGENT, DiscordBot.TRIGGER_TYPE, connectionId, Environment.DEVELOPMENT, true);
    }

    private Deployment deployWorkflow(String label, long connectionId) {
        return deploy(
            label, ProjectWorkflowType.WORKFLOW, NEW_MESSAGE_TYPE, connectionId, Environment.DEVELOPMENT, true);
    }

    private static ProjectDeploymentDTO.Builder deploymentBuilder(
        long projectId, int projectVersion, Environment environment, boolean enabled) {

        return ProjectDeploymentDTO.builder()
            .enabled(enabled)
            .environment(environment)
            .name("Deployment")
            .projectId(projectId)
            .projectVersion(projectVersion);
    }

    private ProjectDeploymentWorkflow getProjectDeploymentWorkflow(long projectDeploymentId) {
        return projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(projectDeploymentId)
            .getFirst();
    }

    private String getWorkflowId(long projectId, int projectVersion) {
        return projectWorkflowRepository.findAllByProjectIdAndProjectVersion(projectId, projectVersion)
            .getFirst()
            .getWorkflowId();
    }

    private String getWorkflowId(long projectId, int projectVersion, String label) {
        return projectWorkflowRepository.findAllByProjectIdAndProjectVersion(projectId, projectVersion)
            .stream()
            .map(ProjectWorkflow::getWorkflowId)
            .filter(workflowId -> {
                Workflow workflow = workflowService.getWorkflow(workflowId);

                return Objects.equals(workflow.getLabel(), label);
            })
            .findFirst()
            .orElseThrow();
    }

    private static String inUseMessage(String name) {
        return ("The Microsoft Teams bot of this connection already serves %s. One bot serves one workflow or agent: " +
            "register another bot for this one.").formatted(name);
    }

    private void updateDeployment(
        Deployment deployment, int projectVersion, boolean enabled,
        List<ProjectDeploymentWorkflowConnection> connections) {

        ProjectDeploymentDTO projectDeploymentDTO = projectDeploymentFacade.getProjectDeployment(deployment.id());

        projectDeploymentFacade.updateProjectDeployment(
            deploymentBuilder(deployment.projectId(), projectVersion, Environment.DEVELOPMENT, enabled)
                .id(deployment.id())
                .version(projectDeploymentDTO.version())
                .projectDeploymentWorkflows(
                    List.of(workflowDTO(getWorkflowId(deployment.projectId(), projectVersion), connections)))
                .build());
    }

    private void updateDraftWorkflow(long projectId, String label, String definition) {
        Workflow workflow = workflowService.getWorkflow(getWorkflowId(projectId, 2, label));

        workflowService.update(workflow.getId(), definition, workflow.getVersion());
    }

    private static ProjectDeploymentWorkflowDTO workflowDTO(
        String workflowId, List<ProjectDeploymentWorkflowConnection> connections) {

        return new ProjectDeploymentWorkflowDTO(
            connections, null, null, Map.of(), true, null, null, null, null, null, null, null, null, 0, workflowId,
            null);
    }

    private record Deployment(
        long id, long projectId, List<ProjectDeploymentWorkflowConnection> connections) {
    }

    static class DiscordBotsChangedListener {

        private final AtomicInteger count = new AtomicInteger();

        void clear() {
            count.set(0);
        }

        int getAndClearCount() {
            return count.getAndSet(0);
        }

        @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
        public void onDiscordBotsChangedEvent(DiscordBotsChangedEvent discordBotsChangedEvent) {
            count.incrementAndGet();
        }
    }
}
