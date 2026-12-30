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

package com.bytechef.automation.ai.agent.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.automation.ai.agent.config.AutomationAiAgentIntTestConfiguration;
import com.bytechef.automation.ai.agent.domain.AiAgent;
import com.bytechef.automation.ai.agent.domain.AiAgentChannel;
import com.bytechef.automation.ai.agent.domain.AiAgentElement;
import com.bytechef.automation.ai.agent.domain.AiAgentVersion;
import com.bytechef.automation.ai.agent.repository.AiAgentChannelRepository;
import com.bytechef.automation.ai.agent.repository.AiAgentElementRepository;
import com.bytechef.automation.ai.agent.repository.AiAgentRepository;
import com.bytechef.automation.ai.agent.repository.AiAgentVersionRepository;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.ProjectWorkflowRepository;
import com.bytechef.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = AutomationAiAgentIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
class AiAgentServiceIntTest {

    @Autowired
    private AiAgentService agentService;

    @Autowired
    private AiAgentChannelService agentChannelService;

    @Autowired
    private AiAgentElementService agentElementService;

    @Autowired
    private AiAgentVersionService agentVersionService;

    @Autowired
    private AiAgentRepository agentRepository;

    @Autowired
    private AiAgentVersionRepository agentVersionRepository;

    @Autowired
    private AiAgentChannelRepository agentChannelRepository;

    @Autowired
    private AiAgentElementRepository agentElementRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private ProjectWorkflowRepository projectWorkflowRepository;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    private Project project;
    private Workspace workspace;

    @BeforeEach
    void beforeEach() {
        workspace = workspaceRepository.save(new Workspace("test-workspace"));

        project = createProject("test-project");
    }

    @AfterEach
    void afterEach() {
        agentVersionRepository.deleteAll();
        agentElementRepository.deleteAll();
        agentChannelRepository.deleteAll();
        agentRepository.deleteAll();
        projectWorkflowRepository.deleteAll();
        projectRepository.deleteAll();
        workspaceRepository.deleteAll();
    }

    @Test
    void testCreateAndFetchAgent() {
        AiAgent agent = new AiAgent();

        agent.setName("support-bot");
        agent.setTitle("Support Bot");
        agent.setProjectWorkflowUuid(UUID.randomUUID());
        agent.setUuid(UUID.randomUUID());

        AiAgent saved = agentService.create(agent);

        assertThat(saved.getId()).isNotNull();
        assertThat(agentService.getAgent(saved.getId())
            .getName()).isEqualTo("support-bot");
    }

    @Test
    void testFetchAgentReturnsEmptyForMissingId() {
        Optional<AiAgent> fetchedAgent = agentService.fetchAgent(Long.MAX_VALUE);

        assertThat(fetchedAgent).isEmpty();
    }

    @Test
    void testUpdateAgent() {
        AiAgent agent = agentService.create(getAgent("support-bot"));

        agent.setTitle("Updated Title");
        agent.setDescription("Updated description");

        AiAgent updated = agentService.update(agent);

        assertThat(updated.getTitle()).isEqualTo("Updated Title");
        assertThat(updated.getDescription()).isEqualTo("Updated description");
    }

    @Test
    void testUpdateRespondentsSavesTheAgent() {
        AiAgent agent = agentService.create(getAgent("support-bot"));

        Map<String, Object> settings = Map.of(
            "respondents", List.of(Map.of("place", "BYTECHEF", "id", "ana@example.com")));

        agent.setSettings(settings);

        AiAgent updatedAgent = agentService.updateRespondents(agent, 0, 1);

        AiAgent savedAgent = agentService.getAgent(updatedAgent.getId());

        assertThat(savedAgent.getSettings()).isEqualTo(settings);
    }

    @Test
    void testDeleteAgent() {
        AiAgent agent = agentService.create(getAgent("support-bot"));

        agentService.delete(agent.getId());

        assertThat(agentRepository.findById(agent.getId())).isEmpty();
    }

    @Test
    void testGetAgentsFiltersByWorkspace() {
        AiAgent workspaceAgent = getAgent("workspace-bot");

        workspaceAgent.setWorkspaceId(42L);

        agentService.create(workspaceAgent);
        agentService.create(getAgent("workspaceless-bot"));

        assertThat(agentService.getAgents(42L))
            .extracting(AiAgent::getName)
            .containsExactly("workspace-bot");

        assertThat(agentService.getAgents(null))
            .hasSize(2);
    }

    @Test
    void testGetSubAgentReferencingAgents() {
        AiAgent parentAgent = agentService.create(getAgent("parent-bot"));
        AiAgent subAgent = agentService.create(getAgent("sub-bot"));
        AiAgent unrelatedAgent = agentService.create(getAgent("unrelated-bot"));

        AiAgentElement subAgentElement = new AiAgentElement(parentAgent.getId(), AiAgentElement.KIND_SUB_AGENT);

        subAgentElement.setReferenceId(subAgent.getId());

        agentElementService.create(subAgentElement);

        List<AiAgent> referencingAgents = agentService.getSubAgentReferencingAgents(subAgent.getId());

        assertThat(referencingAgents)
            .extracting(AiAgent::getId)
            .containsExactly(parentAgent.getId());

        assertThat(agentService.getSubAgentReferencingAgents(unrelatedAgent.getId())).isEmpty();
    }

    @Test
    void testGetProjectAgentsReturnsEveryAgentOfTheProject() {
        AiAgent firstAgent = agentService.create(getAgent("first-agent"));
        AiAgent secondAgent = agentService.create(getAgent("second-agent"));

        assertThat(agentService.getProjectAgents(project.getId()))
            .extracting(AiAgent::getId)
            .containsExactlyInAnyOrder(firstAgent.getId(), secondAgent.getId());
    }

    @Test
    void testProjectMembershipResolvesThroughProjectWorkflow() {
        Project otherProject = createProject("other-project");

        AiAgent firstAgent = agentService.create(getAgent("first-agent"));
        AiAgent secondAgent = agentService.create(getAgent("second-agent"));
        AiAgent otherAgent = agentService.create(getAgent("other-agent", otherProject));

        projectWorkflowRepository.save(
            new ProjectWorkflow(project.getId(), 2, UUID.randomUUID()
                .toString(), firstAgent.getProjectWorkflowUuid()));
        projectWorkflowRepository.save(
            new ProjectWorkflow(project.getId(), 2, UUID.randomUUID()
                .toString(), secondAgent.getProjectWorkflowUuid()));

        assertThat(agentService.getProjectAgents(project.getId()))
            .extracting(AiAgent::getId)
            .containsExactly(firstAgent.getId(), secondAgent.getId());
        assertThat(agentService.getProjectAgents(otherProject.getId()))
            .extracting(AiAgent::getId)
            .containsExactly(otherAgent.getId());

        assertThat(agentService.getProjectId(firstAgent)).isEqualTo(project.getId());
        assertThat(agentService.getProjectId(secondAgent)).isEqualTo(project.getId());
        assertThat(agentService.getProjectId(otherAgent)).isEqualTo(otherProject.getId());

        assertThat(agentService.getProjectIds(List.of(firstAgent, secondAgent, otherAgent)))
            .isEqualTo(
                Map.of(
                    firstAgent.getId(), project.getId(), secondAgent.getId(), project.getId(), otherAgent.getId(),
                    otherProject.getId()));
    }

    @Test
    void testAgentWithoutProjectWorkflowHasNoProject() {
        AiAgent orphanAgent = new AiAgent();

        orphanAgent.setName("orphan-agent");
        orphanAgent.setTitle("orphan-agent");
        orphanAgent.setProjectWorkflowUuid(UUID.randomUUID());
        orphanAgent.setUuid(UUID.randomUUID());

        AiAgent savedOrphanAgent = agentService.create(orphanAgent);
        AiAgent agent = agentService.create(getAgent("with-project"));

        assertThatThrownBy(() -> agentService.getProjectId(savedOrphanAgent))
            .isInstanceOf(IllegalStateException.class);

        assertThat(agentService.getProjectIds(List.of(savedOrphanAgent, agent)))
            .isEqualTo(Map.of(agent.getId(), project.getId()));
        assertThat(agentService.getProjectIds(List.of())).isEmpty();
    }

    @Test
    void testUpdateKeepsProjectWorkflowUuid() {
        AiAgent agent = agentService.create(getAgent("keeps-uuid"));
        UUID projectWorkflowUuid = agent.getProjectWorkflowUuid();

        agent.setTitle("Renamed");

        AiAgent updatedAgent = agentService.update(agent);

        assertThat(updatedAgent.getProjectWorkflowUuid()).isEqualTo(projectWorkflowUuid);
    }

    @Test
    void testChannelsAndElementsCascadeOnDelete() {
        AiAgent agent = agentService.create(getAgent("support-bot"));

        AiAgentChannel channel = new AiAgentChannel(agent.getId(), "WEBHOOK");

        agentChannelService.create(channel);

        AiAgentElement element = new AiAgentElement(agent.getId(), "TOOL");

        agentElementService.create(element);

        assertThat(agentChannelService.getByAgentId(agent.getId())).hasSize(1);
        assertThat(agentElementService.getByAgentId(agent.getId())).hasSize(1);

        agentService.delete(agent.getId());

        assertThat(agentChannelRepository.findAllByAgentIdOrderByPositionAsc(agent.getId())).isEmpty();
        assertThat(agentElementRepository.findAllByAgentIdOrderByPositionAsc(agent.getId())).isEmpty();
    }

    @Test
    void testAgentUuidIsUnique() {
        AiAgent agent = agentService.create(getAgent("first-agent"));

        AiAgent duplicateUuidAgent = getAgent("second-agent");

        duplicateUuidAgent.setUuid(agent.getUuid());

        assertThatThrownBy(() -> agentService.create(duplicateUuidAgent))
            .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void testAgentNameIsUniquePerWorkspace() {
        AiAgent agent = getAgent("support-bot");

        agent.setWorkspaceId(workspace.getId());

        agentService.create(agent);

        AiAgent otherWorkspaceAgent = getAgent("support-bot");

        otherWorkspaceAgent.setWorkspaceId(workspace.getId() + 1);

        assertThat(agentService.create(otherWorkspaceAgent)
            .getId()).isNotNull();

        AiAgent duplicateNameAgent = getAgent("support-bot");

        duplicateNameAgent.setWorkspaceId(workspace.getId());

        assertThatThrownBy(() -> agentService.create(duplicateNameAgent))
            .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void testUnsetSettingsAndParametersPersistAsEmptyMaps() {
        AiAgent agent = agentService.create(getAgent("support-bot"));

        AiAgentChannel channel = agentChannelService.create(new AiAgentChannel(agent.getId(), "WEBHOOK"));
        AiAgentElement element = agentElementService.create(new AiAgentElement(agent.getId(), "TOOL"));

        assertThat(agentService.getAgent(agent.getId())
            .getSettings()).isEmpty();
        assertThat(agentChannelService.getAgentChannel(channel.getId())
            .getParameters()).isEmpty();
        assertThat(agentElementService.getAgentElement(element.getId())
            .getParameters()).isEmpty();
    }

    @Test
    void testFetchAgentByUuid() {
        AiAgent agent = agentService.create(getAgent("support-bot"));

        assertThat(agentService.fetchAgentByUuid(agent.getUuid()))
            .map(AiAgent::getId)
            .contains(agent.getId());
        assertThat(agentService.fetchAgentByUuid(UUID.randomUUID())).isEmpty();
    }

    @Test
    void testUpdateWithStaleVersionThrows() {
        AiAgent agent = agentService.create(getAgent("support-bot"));
        AiAgent staleAgent = agentService.getAgent(agent.getId());

        agent.setTitle("First Update");

        agentService.update(agent);

        staleAgent.setTitle("Stale Update");

        assertThatThrownBy(() -> agentService.update(staleAgent))
            .isInstanceOf(OptimisticLockingFailureException.class);

        assertThat(agentService.getAgent(agent.getId())
            .getTitle()).isEqualTo("First Update");
    }

    @Test
    void testSettingsAndParametersRoundTrip() {
        AiAgent agent = getAgent("support-bot");

        Map<String, Object> settings = Map.of(
            "builtInTools", Map.of("webSearch", true, "codeExecution", false), "webSearchConnectionId", 7);

        agent.setSettings(settings);

        AiAgent savedAgent = agentService.create(agent);

        AiAgentChannel channel = new AiAgentChannel(savedAgent.getId(), "WEBHOOK");

        channel.setConnectionId(11L);
        channel.setParameters(Map.of("path", "/hook", "headers", List.of("a", "b")));

        AiAgentChannel savedChannel = agentChannelService.create(channel);

        AiAgentElement element = new AiAgentElement(savedAgent.getId(), AiAgentElement.KIND_TOOL);

        element.setConnectionId(13L);
        element.setReferenceId(17L);
        element.setParameters(
            Map.of(AiAgentElement.PARAM_COMPONENT_NAME, "slack", AiAgentElement.PARAM_REQUIRES_APPROVAL, true));

        AiAgentElement savedElement = agentElementService.create(element);

        assertThat(agentService.getAgent(savedAgent.getId())
            .getSettings()).isEqualTo(settings);

        AiAgentChannel fetchedChannel = agentChannelService.getAgentChannel(savedChannel.getId());

        assertThat(fetchedChannel.getParameters()).isEqualTo(Map.of("path", "/hook", "headers", List.of("a", "b")));
        assertThat(fetchedChannel.getConnectionId()).isEqualTo(11L);

        AiAgentElement fetchedElement = agentElementService.getAgentElement(savedElement.getId());

        assertThat(fetchedElement.getParameters()).isEqualTo(
            Map.of(AiAgentElement.PARAM_COMPONENT_NAME, "slack", AiAgentElement.PARAM_REQUIRES_APPROVAL, true));
        assertThat(fetchedElement.getConnectionId()).isEqualTo(13L);
        assertThat(fetchedElement.getReferenceId()).isEqualTo(17L);
    }

    @Test
    void testChannelsAndElementsAreOrderedByPosition() {
        AiAgent agent = agentService.create(getAgent("support-bot"));

        for (int position : List.of(2, 0, 1)) {
            AiAgentChannel channel = new AiAgentChannel(agent.getId(), "CHANNEL_" + position);

            channel.setPosition(position);

            agentChannelService.create(channel);

            AiAgentElement element = new AiAgentElement(agent.getId(), "KIND_" + position);

            element.setPosition(position);

            agentElementService.create(element);
        }

        assertThat(agentChannelService.getByAgentId(agent.getId()))
            .extracting(AiAgentChannel::getChannelType)
            .containsExactly("CHANNEL_0", "CHANNEL_1", "CHANNEL_2");
        assertThat(agentElementService.getByAgentId(agent.getId()))
            .extracting(AiAgentElement::getKind)
            .containsExactly("KIND_0", "KIND_1", "KIND_2");
    }

    @Test
    void testSaveAgentVersionUpdatesExistingProjectVersion() {
        UUID projectWorkflowUuid = UUID.randomUUID();

        AiAgentVersion firstAgentVersion = agentVersionService.save(
            project.getId(), 1, projectWorkflowUuid, "{\"title\":\"First\"}");
        AiAgentVersion secondAgentVersion = agentVersionService.save(
            project.getId(), 1, projectWorkflowUuid, "{\"title\":\"Second\"}");

        assertThat(secondAgentVersion.getId()).isEqualTo(firstAgentVersion.getId());
        assertThat(agentVersionRepository.count()).isEqualTo(1);
        assertThat(agentVersionService.fetchAgentVersion(projectWorkflowUuid, 1))
            .map(AiAgentVersion::getDefinition)
            .contains("{\"title\":\"Second\"}");
        assertThat(agentVersionService.fetchAgentVersion(projectWorkflowUuid, 2)).isEmpty();
    }

    @Test
    void testGetProjectAgentVersionsFiltersAndOrdersById() {
        Project otherProject = createProject("other-project");

        AiAgentVersion firstAgentVersion = agentVersionService.save(project.getId(), 1, UUID.randomUUID(), "{}");
        AiAgentVersion secondAgentVersion = agentVersionService.save(project.getId(), 1, UUID.randomUUID(), "{}");

        agentVersionService.save(project.getId(), 2, UUID.randomUUID(), "{}");
        agentVersionService.save(otherProject.getId(), 1, UUID.randomUUID(), "{}");

        assertThat(agentVersionService.getProjectAgentVersions(project.getId(), 1))
            .extracting(AiAgentVersion::getId)
            .containsExactly(firstAgentVersion.getId(), secondAgentVersion.getId());
    }

    @Test
    void testDeleteProjectAgentVersionsKeepsOtherProjects() {
        Project otherProject = createProject("other-project");

        agentVersionService.save(project.getId(), 1, UUID.randomUUID(), "{}");
        agentVersionService.save(project.getId(), 2, UUID.randomUUID(), "{}");

        AiAgentVersion otherAgentVersion = agentVersionService.save(otherProject.getId(), 1, UUID.randomUUID(), "{}");

        agentVersionService.deleteProjectAgentVersions(project.getId());

        assertThat(agentVersionService.getProjectAgentVersions(project.getId(), 1)).isEmpty();
        assertThat(agentVersionService.getProjectAgentVersions(project.getId(), 2)).isEmpty();
        assertThat(agentVersionService.getProjectAgentVersions(otherProject.getId(), 1))
            .extracting(AiAgentVersion::getId)
            .containsExactly(otherAgentVersion.getId());
    }

    private Project createProject(String name) {
        Project newProject = Project.builder()
            .description(name)
            .name(name)
            .workspaceId(workspace.getId())
            .build();

        return projectRepository.save(newProject);
    }

    private AiAgent getAgent(String name) {
        return getAgent(name, project);
    }

    private AiAgent getAgent(String name, Project agentProject) {
        UUID projectWorkflowUuid = UUID.randomUUID();

        projectWorkflowRepository.save(
            new ProjectWorkflow(agentProject.getId(), 1, UUID.randomUUID()
                .toString(), projectWorkflowUuid));

        AiAgent agent = new AiAgent();

        agent.setName(name);
        agent.setTitle(name);
        agent.setProjectWorkflowUuid(projectWorkflowUuid);
        agent.setUuid(UUID.randomUUID());

        return agent;
    }
}
