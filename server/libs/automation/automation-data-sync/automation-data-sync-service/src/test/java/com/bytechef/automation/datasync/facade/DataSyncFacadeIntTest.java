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

package com.bytechef.automation.datasync.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.repository.WorkflowCrudRepository;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.ProjectFacadeImpl;
import com.bytechef.automation.configuration.facade.ProjectVersionWorkflowChangeFacade;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.ownership.ProjectOwner;
import com.bytechef.automation.configuration.repository.ProjectDeploymentRepository;
import com.bytechef.automation.configuration.repository.ProjectDeploymentWorkflowRepository;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.ProjectWorkflowRepository;
import com.bytechef.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.automation.configuration.security.AutomationMethodSecurityConfiguration;
import com.bytechef.automation.configuration.security.ProjectVisibilityFilter;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.PreBuiltTemplateService;
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier;
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier.CodeWorkflowInfo;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.service.SharedTemplateService;
import com.bytechef.automation.configuration.util.ComponentDefinitionHelper;
import com.bytechef.automation.datasync.config.AutomationDataSyncIntTestConfiguration;
import com.bytechef.automation.datasync.config.AutomationDataSyncIntTestConfiguration.WorkspaceConnectionFixture;
import com.bytechef.automation.datasync.domain.DataSync;
import com.bytechef.automation.datasync.domain.DataSync.TriggerType;
import com.bytechef.automation.datasync.domain.DataSyncElement;
import com.bytechef.automation.datasync.domain.DataSyncElement.Kind;
import com.bytechef.automation.datasync.dto.DataSyncDTO;
import com.bytechef.automation.datasync.dto.DataSyncDeploymentDTO;
import com.bytechef.automation.datasync.dto.DataSyncElementChangeDTO;
import com.bytechef.automation.datasync.dto.DataSyncFieldDTO;
import com.bytechef.automation.datasync.dto.DataSyncVersionDTO;
import com.bytechef.automation.datasync.exception.DataSyncErrorType;
import com.bytechef.automation.datasync.repository.DataSyncElementRepository;
import com.bytechef.automation.datasync.repository.DataSyncRepository;
import com.bytechef.automation.datasync.security.DataSyncElementVisibilityProvider;
import com.bytechef.automation.datasync.security.DataSyncVisibilityProvider;
import com.bytechef.automation.datasync.service.DataSyncService;
import com.bytechef.automation.datasync.tool.DataSyncToolCallbacksFactory;
import com.bytechef.automation.datasync.util.DataSyncWorkflowUtils;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.category.service.CategoryService;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.domain.Option;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.WorkflowTestConfiguration;
import com.bytechef.platform.configuration.domain.WorkflowTestConfigurationConnection;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.file.storage.SharedTemplateFileStorage;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.platform.security.web.mcp.TestMcpApiKeyAuthentications;
import com.bytechef.platform.tag.service.TagService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.io.Serializable;
import java.time.Instant;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.type.TypeReference;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = AutomationDataSyncIntTestConfiguration.class,
    properties = "bytechef.workflow.repository.jdbc.enabled=true")
@Import(PostgreSQLContainerConfiguration.class)
class DataSyncFacadeIntTest {

    @Autowired
    private DataSyncElementVisibilityProvider dataSyncElementVisibilityProvider;

    @Autowired
    private DataSyncFacade dataSyncFacade;

    @Autowired
    private DataSyncVisibilityProvider dataSyncVisibilityProvider;

    @Autowired
    private ProjectCodeWorkflowInfoSupplier projectCodeWorkflowInfoSupplier;

    @Autowired
    private ProjectOwnershipService projectOwnershipService;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private ProjectWorkflowService projectWorkflowService;

    @Autowired
    private WorkflowService workflowService;

    @Autowired
    private WorkflowTestConfigurationService workflowTestConfigurationService;

    @Autowired
    private DataSyncRepository dataSyncRepository;

    @Autowired
    private DataSyncElementRepository dataSyncElementRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private ProjectWorkflowRepository projectWorkflowRepository;

    @Autowired
    private ProjectDeploymentRepository projectDeploymentRepository;

    @Autowired
    private ProjectDeploymentWorkflowRepository projectDeploymentWorkflowRepository;

    @Autowired
    private WorkflowCrudRepository workflowCrudRepository;

    @Autowired
    private WorkspaceConnectionFixture workspaceConnectionFixture;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    @Autowired
    private ClusterElementDefinitionFacade clusterElementDefinitionFacade;

    @Autowired
    private ComponentDefinitionService componentDefinitionService;

    @Autowired
    private ProjectDeploymentFacade projectDeploymentFacade;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @MockitoSpyBean
    private DataSyncService dataSyncService;

    private Long workspaceId;

    @BeforeEach
    void beforeEach() {
        Workspace workspace = workspaceRepository.save(new Workspace("ws"));

        workspaceId = workspace.getId();

        workspaceConnectionFixture.create(workspaceId);

        Mockito.when(componentDefinitionService.fetchComponentDefinition(Mockito.anyString(), Mockito.any()))
            .thenReturn(Optional.of(Mockito.mock(ComponentDefinition.class)));
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();

        Mockito.reset(clusterElementDefinitionFacade, componentDefinitionService, projectDeploymentFacade);

        projectDeploymentWorkflowRepository.deleteAll();
        projectDeploymentRepository.deleteAll();
        dataSyncElementRepository.deleteAll();
        dataSyncRepository.deleteAll();
        projectWorkflowRepository.deleteAll();

        for (Workflow workflow : workflowCrudRepository.findAll()) {
            workflowCrudRepository.deleteById(workflow.getId());
        }

        projectRepository.deleteAll();
        workspaceConnectionFixture.deleteAll();
        workspaceRepository.deleteAll();
    }

    @Test
    void testCreateWithoutProjectCreatesOrdinaryProjectNamedAfterTitle() {
        DataSyncDTO dataSyncDTO = dataSyncFacade.createDataSync("CRM to DB", "nightly", workspaceId, null);

        Project project = projectService.getProject(dataSyncDTO.projectId());

        assertThat(project.getName()).isEqualTo("CRM to DB");
        assertThat(project.getDescription()).isEqualTo("nightly");
        assertThat(project.getWorkspaceId()).isEqualTo(workspaceId);
        assertThat(
            projectOwnershipService.getOwnedProjectIds(List.of(project.getId()), EnumSet.allOf(ProjectOwner.class)))
                .isEmpty();
        assertThat(dataSyncDTO.dataSync()
            .getName()).isEqualTo("crm-to-db");
        assertThat(dataSyncDTO.dataSync()
            .getTriggerType()).isEqualTo(TriggerType.MANUAL);

        ProjectWorkflow projectWorkflow = projectWorkflowService
            .fetchProjectWorkflow(
                project.getId(), project.getLastProjectVersion(), String.valueOf(dataSyncDTO.dataSync()
                    .getProjectWorkflowUuid()))
            .orElseThrow();

        assertThat(projectWorkflow.getType()).isEqualTo(ProjectWorkflowType.DATA_SYNC);
        assertThat(projectWorkflow.getWorkflowId()).isEqualTo(dataSyncDTO.draftWorkflowId());

        Workflow draft = workflowService.getWorkflow(dataSyncDTO.draftWorkflowId());

        Map<String, Object> definition = JsonUtils.read(draft.getDefinition(), new TypeReference<>() {});

        assertThat(definition).containsKey("triggers");
        assertThat(projectService.getProjects(null, null, null, null, null, workspaceId))
            .anyMatch(candidate -> candidate.getId()
                .equals(project.getId()));
    }

    @Test
    void testCreateWithoutProjectSuffixesCollidingProjectName() {
        dataSyncFacade.createDataSync("Orders", null, workspaceId, null);

        DataSyncDTO second = dataSyncFacade.createDataSync("Orders", null, workspaceId, null);

        assertThat(projectService.getProject(second.projectId())
            .getName()).isEqualTo("Orders (2)");
    }

    @Test
    void testCreateInExistingProjectAddsDataSyncWorkflow() {
        Project project = saveOrdinaryProject("Existing");
        String ordinaryWorkflowId = addOrdinaryWorkflow(project);

        DataSyncDTO dataSyncDTO = dataSyncFacade.createDataSync("Sync", null, workspaceId, project.getId());

        assertThat(dataSyncDTO.projectId()).isEqualTo(project.getId());
        assertThat(projectService.getProjects(null, null, null, null, null, workspaceId))
            .extracting(Project::getId)
            .containsExactly(project.getId());
        assertThat(projectWorkflowService.getProjectWorkflowIds(project.getId(), project.getLastProjectVersion()))
            .containsExactlyInAnyOrder(ordinaryWorkflowId, dataSyncDTO.draftWorkflowId());
    }

    @Test
    void testCreateInProjectOfAnotherWorkspaceIsRefused() {
        Workspace otherWorkspace = workspaceRepository.save(new Workspace("other"));

        Project otherProject = new Project();

        otherProject.setName("Foreign");
        otherProject.setWorkspaceId(otherWorkspace.getId());

        Project savedOtherProject = projectService.create(otherProject);

        assertThatThrownBy(
            () -> dataSyncFacade.createDataSync("Sync", null, workspaceId, savedOtherProject.getId()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(dataSyncRepository.count()).isZero();
    }

    @Test
    void testCreateInOwnedProjectIsRefused() {
        Project ownedProject = saveOrdinaryProject(AutomationDataSyncIntTestConfiguration.OWNED_PROJECT_NAME);

        assertThatThrownBy(() -> dataSyncFacade.createDataSync("Sync", null, workspaceId, ownedProject.getId()))
            .isInstanceOf(IllegalArgumentException.class);
        assertThat(dataSyncRepository.count()).isZero();
    }

    @Test
    void testCreateInCodeProjectIsRefused() {
        Project codeProject = saveCodeProject("Code");

        assertThatThrownBy(() -> dataSyncFacade.createDataSync("Sync", null, workspaceId, codeProject.getId()))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("defined by code");
        assertThat(dataSyncRepository.count()).isZero();
    }

    @Test
    void testCopyIntoCodeProjectIsRefused() {
        long sourceProjectId = dataSyncFacade.createDataSync("Sync", null, workspaceId, null)
            .projectId();

        Project codeProject = saveCodeProject("Code");

        assertThatThrownBy(
            () -> dataSyncFacade.copyProjectDataSyncs(sourceProjectId, codeProject.getId(), workspaceId))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("defined by code");
        assertThat(dataSyncRepository.count()).isEqualTo(1);
    }

    @Test
    void testRenameToBlankTitleIsRefused() {
        long id = dataSyncFacade.createDataSync("Sync", null, workspaceId, null)
            .dataSync()
            .getId();

        assertThatThrownBy(() -> dataSyncFacade.updateDataSync(id, "  ", null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("must not be blank");
    }

    @Test
    void testTwoSyncsInOneProjectResolveTheirOwnDraftWorkflows() {
        Project project = saveOrdinaryProject("Shared");
        String ordinaryWorkflowId = addOrdinaryWorkflow(project);

        Workflow agentWorkflow = workflowService.create(
            JsonUtils.write(Map.of("label", "agent", "tasks", List.of())), Workflow.Format.JSON,
            Workflow.SourceType.JDBC);

        projectWorkflowService.addWorkflow(
            project.getId(), project.getLastProjectVersion(), agentWorkflow.getId(), ProjectWorkflowType.AI_AGENT);

        DataSyncDTO first = dataSyncFacade.createDataSync("First", null, workspaceId, project.getId());
        DataSyncDTO second = dataSyncFacade.createDataSync("Second", null, workspaceId, project.getId());

        long firstId = first.dataSync()
            .getId();
        long secondId = second.dataSync()
            .getId();

        dataSyncFacade.setDataSyncElement(firstId, Kind.SOURCE, "csvFile", 1, "read", Map.of(), 1L);
        dataSyncFacade.setDataSyncElement(secondId, Kind.SOURCE, "jsonFile", 1, "read", Map.of(), 3L);

        assertThat(List.of(first.projectId(), second.projectId())).containsOnly(project.getId());
        assertThat(first.draftWorkflowId()).isNotEqualTo(second.draftWorkflowId())
            .isNotIn(ordinaryWorkflowId, agentWorkflow.getId());
        assertThat(second.draftWorkflowId()).isNotIn(ordinaryWorkflowId, agentWorkflow.getId());

        assertThat(readDraftDataSyncId(firstId)).isEqualTo(firstId);
        assertThat(readDraftDataSyncId(secondId)).isEqualTo(secondId);
        assertThat(dataSyncFacade.getDataSyncs(workspaceId))
            .extracting(DataSyncDTO::draftWorkflowId)
            .containsExactlyInAnyOrder(first.draftWorkflowId(), second.draftWorkflowId());
    }

    @Test
    void testDataSyncsFollowTheVisibilityOfTheirProject() {
        DataSyncDTO sharedDataSyncDTO = dataSyncFacade.createDataSync("Shared", null, workspaceId, null);
        DataSyncDTO privateDataSyncDTO = dataSyncFacade.createDataSync("Private", null, workspaceId, null);

        long privateDataSyncId = dataSyncId(privateDataSyncDTO);

        dataSyncFacade.setDataSyncElement(privateDataSyncId, Kind.SOURCE, "csvFile", 1, "read", Map.of(), 1L);

        Project project = projectService.getProject(privateDataSyncDTO.projectId());

        project.setVisibility(ResourceVisibility.PRIVATE);

        projectRepository.save(project);

        assertThat(dataSyncFacade.getDataSyncs(workspaceId)).extracting(this::dataSyncId)
            .containsExactly(dataSyncId(sharedDataSyncDTO));

        DataSyncElement element = dataSyncElementRepository.findAll()
            .iterator()
            .next();

        assertThat(dataSyncVisibilityProvider.visibilityResourceType()).isEqualTo("Project");
        assertThat(
            List.of(
                dataSyncVisibilityProvider.fetchVisibility(privateDataSyncId)
                    .orElseThrow(),
                dataSyncElementVisibilityProvider.fetchVisibility(element.getId())
                    .orElseThrow()))
                        .allSatisfy(visibilityRecord -> {
                            assertThat(visibilityRecord.id()).isEqualTo(privateDataSyncDTO.projectId());
                            assertThat(visibilityRecord.visibility()).isEqualTo(ResourceVisibility.PRIVATE);
                        });
        assertThat(dataSyncVisibilityProvider.fetchVisibility(Long.MAX_VALUE)).isEmpty();
    }

    @Test
    void testGetDataSyncsWhileADataSyncIsBeingDeleted() {
        long id = createFullyConfigured();
        long deletedId = createFullyConfigured();

        try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
            deleteDataSyncBeforeProjectIdsAreRead(deletedId, executorService);

            assertThat(dataSyncFacade.getDataSyncs(workspaceId)).extracting(this::dataSyncId)
                .containsExactlyInAnyOrder(id, deletedId);
        }

        assertThat(dataSyncFacade.getDataSyncs(workspaceId)).extracting(this::dataSyncId)
            .containsExactly(id);
    }

    @Test
    void testGetDataSyncDeploymentsWhileADataSyncIsBeingDeleted() {
        long deletedId = createFullyConfigured();

        try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
            deleteDataSyncBeforeProjectIdsAreRead(deletedId, executorService);

            assertThat(dataSyncFacade.getDataSyncDeployments(workspaceId)).isEmpty();
        }

        assertThat(dataSyncRepository.existsById(deletedId)).isFalse();
    }

    @Test
    void testSyncAddedAfterPublishReportsUnpublished() {
        long firstId = createFullyConfigured();
        long projectId = dataSyncFacade.getDataSync(firstId)
            .projectId();

        publishProject(projectId, null);

        DataSyncDTO second = dataSyncFacade.createDataSync("Second", null, workspaceId, projectId);

        assertThat(second.projectId()).isEqualTo(projectId);
        assertThat(second.lastPublishedVersion()).isZero();
        assertThat(dataSyncFacade.getDataSync(firstId)
            .lastPublishedVersion()).isEqualTo(1);
    }

    @Test
    void testLastModifiedDateFollowsDraftWorkflow() {
        DataSyncDTO dataSyncDTO = dataSyncFacade.createDataSync("Sync", null, workspaceId, null);
        long id = dataSyncDTO.dataSync()
            .getId();

        Instant rowLastModifiedDate = dataSyncRepository.findById(id)
            .orElseThrow()
            .getLastModifiedDate();

        Instant createdLastModifiedDate = dataSyncDTO.lastModifiedDate();

        dataSyncFacade.setDataSyncElement(id, Kind.SOURCE, "csvFile", 1, "read", Map.of(), 1L);

        DataSyncDTO editedDataSyncDTO = dataSyncFacade.getDataSync(id);

        assertThat(dataSyncRepository.findById(id)
            .orElseThrow()
            .getLastModifiedDate()).isEqualTo(rowLastModifiedDate);
        assertThat(editedDataSyncDTO.lastModifiedDate()).isAfter(createdLastModifiedDate)
            .isAfter(rowLastModifiedDate)
            .isEqualTo(workflowService.getWorkflow(editedDataSyncDTO.draftWorkflowId())
                .getLastModifiedDate());
    }

    @Test
    void testDuplicateTitleGetsSuffixedSlug() {
        dataSyncFacade.createDataSync("Sync", null, workspaceId, null);

        DataSyncDTO second = dataSyncFacade.createDataSync("Sync", null, workspaceId, null);

        assertThat(second.dataSync()
            .getName()).isEqualTo("sync-2");
    }

    @Test
    void testSetElementRegeneratesDraftAndSyncsTestConnection() {
        DataSyncDTO dataSyncDTO = dataSyncFacade.createDataSync("Sync", null, workspaceId, null);
        long id = dataSyncDTO.dataSync()
            .getId();

        dataSyncFacade.setDataSyncElement(
            id, Kind.SOURCE, "csvFile", 1, "read", Map.of("delimiter", ","), 77L);

        Map<String, Object> definition = readDraft(id);

        @SuppressWarnings("unchecked")
        Map<String, Object> task = ((List<Map<String, Object>>) definition.get("tasks")).get(0);

        @SuppressWarnings("unchecked")
        Map<String, Object> clusterElements = (Map<String, Object>) task.get("clusterElements");

        assertThat(clusterElements).containsKey("source")
            .doesNotContainKey("destination");

        assertThat(testConnections(dataSyncDTO.draftWorkflowId(), Environment.DEVELOPMENT))
            .extracting(
                WorkflowTestConfigurationConnection::getWorkflowNodeName,
                WorkflowTestConfigurationConnection::getWorkflowConnectionKey,
                WorkflowTestConfigurationConnection::getConnectionId)
            .contains(tuple(DataSyncWorkflowUtils.TASK_NODE_NAME, DataSyncWorkflowUtils.nodeName(Kind.SOURCE), 77L));
        assertThat(testConnections(dataSyncDTO.draftWorkflowId(), Environment.STAGING)).isEmpty();
        assertThat(testConnections(dataSyncDTO.draftWorkflowId(), Environment.PRODUCTION)).isEmpty();
    }

    @Test
    void testSetElementWritesTestConnectionOnlyForItsEnvironment() {
        DataSyncDTO dataSyncDTO = dataSyncFacade.createDataSync("Sync", null, workspaceId, null);
        long id = dataSyncDTO.dataSync()
            .getId();

        dataSyncFacade.setDataSyncElement(id, Kind.SOURCE, "csvFile", 1, "read", Map.of(), 77L);
        dataSyncFacade.setDataSyncElement(
            id, Kind.SOURCE, "csvFile", 1, "read", Map.of(),
            AutomationDataSyncIntTestConfiguration.STAGING_CONNECTION_ID);

        assertThat(testConnections(dataSyncDTO.draftWorkflowId(), Environment.DEVELOPMENT)).isEmpty();
        assertThat(testConnections(dataSyncDTO.draftWorkflowId(), Environment.STAGING))
            .extracting(
                WorkflowTestConfigurationConnection::getWorkflowConnectionKey,
                WorkflowTestConfigurationConnection::getConnectionId)
            .containsExactly(
                tuple(
                    DataSyncWorkflowUtils.nodeName(Kind.SOURCE),
                    AutomationDataSyncIntTestConfiguration.STAGING_CONNECTION_ID));
        assertThat(testConnections(dataSyncDTO.draftWorkflowId(), Environment.PRODUCTION)).isEmpty();
    }

    @Test
    void testSetElementRejectsConnectionFromAnotherWorkspace() {
        long id = dataSyncFacade.createDataSync("Sync", null, workspaceId, null)
            .dataSync()
            .getId();

        assertThatThrownBy(
            () -> dataSyncFacade.setDataSyncElement(
                id, Kind.SOURCE, "csvFile", 1, "read", Map.of(),
                AutomationDataSyncIntTestConfiguration.FOREIGN_WORKSPACE_CONNECTION_ID))
                    .isInstanceOf(ConfigurationException.class)
                    .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                        .isEqualTo(DataSyncErrorType.CONNECTION_NOT_IN_WORKSPACE.getErrorKey()));

        assertThat(dataSyncElementRepository.findAllByDataSyncIdOrderByKindAsc(id)).isEmpty();
    }

    @Test
    void testSetElementRejectsConnectionOfAnotherComponent() {
        long id = dataSyncFacade.createDataSync("Sync", null, workspaceId, null)
            .dataSync()
            .getId();

        assertThatThrownBy(
            () -> dataSyncFacade.setDataSyncElement(id, Kind.SOURCE, "csvFile", 1, "read", Map.of(), 2L))
                .isInstanceOf(ConfigurationException.class)
                .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(DataSyncErrorType.CONNECTION_COMPONENT_MISMATCH.getErrorKey()));

        assertThat(dataSyncElementRepository.findAllByDataSyncIdOrderByKindAsc(id)).isEmpty();
    }

    @Test
    void testUpdateElementRejectsConnectionFromAnotherWorkspace() {
        long id = createFullyConfigured();

        DataSyncElement source = elementOf(id, Kind.SOURCE);

        assertThatThrownBy(
            () -> dataSyncFacade.updateDataSyncElement(
                source.getId(), Map.of(), AutomationDataSyncIntTestConfiguration.FOREIGN_WORKSPACE_CONNECTION_ID))
                    .isInstanceOf(ConfigurationException.class)
                    .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                        .isEqualTo(DataSyncErrorType.CONNECTION_NOT_IN_WORKSPACE.getErrorKey()));

        assertThat(elementOf(id, Kind.SOURCE).getConnectionId()).isEqualTo(1L);
    }

    @Test
    void testUpdateElementRejectsConnectionOfAnotherComponent() {
        long id = createFullyConfigured();

        DataSyncElement destination = elementOf(id, Kind.DESTINATION);

        assertThatThrownBy(() -> dataSyncFacade.updateDataSyncElement(destination.getId(), Map.of(), 1L))
            .isInstanceOf(ConfigurationException.class)
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(DataSyncErrorType.CONNECTION_COMPONENT_MISMATCH.getErrorKey()));

        assertThat(elementOf(id, Kind.DESTINATION).getConnectionId()).isEqualTo(2L);
    }

    @Test
    void testReplacingSourceComponentDropsProcessor() {
        long id = createFullyConfigured();

        dataSyncFacade.setDataSyncElement(id, Kind.SOURCE, "jsonFile", 1, "read", Map.of(), null);

        assertThat(dataSyncElementRepository.findAllByDataSyncIdOrderByKindAsc(id))
            .extracting(DataSyncElement::getKind)
            .containsExactly(Kind.SOURCE, Kind.DESTINATION);
    }

    @Test
    @SuppressWarnings("unchecked")
    void testGetElementFieldsAsksTheFieldMapperAboutTheDraftWithoutAProcessor() {
        long id = dataSyncFacade.createDataSync("Orders", null, workspaceId, null)
            .dataSync()
            .getId();

        dataSyncFacade.setDataSyncElement(id, Kind.SOURCE, "csvFile", 1, "read", Map.of("delimiter", ";"), 1L);
        dataSyncFacade.setDataSyncElement(id, Kind.DESTINATION, "postgresql", 1, "insert", Map.of(), 2L);

        mockFieldOptions(List.of(new Option(ComponentDsl.option("Order id", "order_id"))));

        assertThat(dataSyncFacade.getDataSyncElementFields(id, Kind.SOURCE))
            .containsExactly(new DataSyncFieldDTO("order_id", "Order id"));

        ArgumentCaptor<Map<String, ?>> extensionsArgumentCaptor = ArgumentCaptor.forClass(Map.class);
        ArgumentCaptor<Map<String, Long>> connectionIdsArgumentCaptor = ArgumentCaptor.forClass(Map.class);

        Mockito.verify(clusterElementDefinitionFacade)
            .executeOptions(
                Mockito.eq("dataStreamProcessor"), Mockito.eq(1), Mockito.eq("fieldMapper"),
                Mockito.eq("mappings[0].sourceField"), Mockito.anyMap(), extensionsArgumentCaptor.capture(),
                Mockito.anyList(), Mockito.any(), Mockito.any(), connectionIdsArgumentCaptor.capture(),
                Mockito.eq(Map.of("source_1", Map.of("delimiter", ";"))), Mockito.anyString());

        assertThat(extensionsArgumentCaptor.getValue()).extractingByKey("clusterElements")
            .asInstanceOf(InstanceOfAssertFactories.MAP)
            .containsKeys("source", "destination")
            .doesNotContainKey("processor");
        assertThat(connectionIdsArgumentCaptor.getValue()).isEqualTo(Map.of("source_1", 1L));
    }

    @Test
    void testGetElementFieldsEvaluatesParametersOutsideATransactionAndLeavesOutBlankNames() {
        long id = dataSyncFacade.createDataSync("Orders", null, workspaceId, null)
            .dataSync()
            .getId();

        dataSyncFacade.setDataSyncElement(id, Kind.SOURCE, "csvFile", 1, "read", Map.of("delimiter", "=';'"), 1L);

        AtomicReference<Boolean> transactionActive = new AtomicReference<>();

        Mockito.when(clusterElementDefinitionFacade.executeOptions(
            Mockito.anyString(), Mockito.anyInt(), Mockito.anyString(), Mockito.anyString(), Mockito.anyMap(),
            Mockito.anyMap(), Mockito.anyList(), Mockito.any(), Mockito.any(), Mockito.anyMap(),
            Mockito.eq(Map.of("source_1", Map.of("delimiter", ";"))), Mockito.anyString()))
            .thenAnswer(invocation -> {
                transactionActive.set(TransactionSynchronizationManager.isActualTransactionActive());

                return List.of(
                    new Option(ComponentDsl.option("Id", "id")), new Option(ComponentDsl.option("Empty", "")));
            });

        assertThat(dataSyncFacade.getDataSyncElementFields(id, Kind.SOURCE))
            .containsExactly(new DataSyncFieldDTO("id", "Id"));
        assertThat(transactionActive.get()).isFalse();
    }

    @Test
    void testGetElementFieldsOfTheDestinationAsksForTheDestinationField() {
        long id = createFullyConfigured();

        dataSyncFacade.getDataSyncElementFields(id, Kind.DESTINATION);

        Mockito.verify(clusterElementDefinitionFacade)
            .executeOptions(
                Mockito.anyString(), Mockito.anyInt(), Mockito.anyString(),
                Mockito.eq("mappings[0].destinationField"), Mockito.anyMap(), Mockito.anyMap(), Mockito.anyList(),
                Mockito.any(), Mockito.any(), Mockito.eq(Map.of("destination_1", 2L)), Mockito.anyMap(),
                Mockito.anyString());
    }

    @Test
    void testAnApiKeyCannotReadFieldsThroughAConnectionOfAnotherEnvironment() {
        long id = createStagingSource();

        mockFieldOptions(List.of(new Option(ComponentDsl.option("Order id", "order_id"))));
        authenticateApiKey(Environment.DEVELOPMENT);

        assertThatThrownBy(() -> dataSyncFacade.getDataSyncElementFields(id, Kind.SOURCE))
            .isInstanceOf(AccessDeniedException.class)
            .hasMessageContaining("STAGING")
            .hasMessageContaining("DEVELOPMENT");

        Mockito.verify(clusterElementDefinitionFacade, Mockito.never())
            .executeOptions(
                Mockito.anyString(), Mockito.anyInt(), Mockito.anyString(), Mockito.anyString(), Mockito.anyMap(),
                Mockito.anyMap(), Mockito.anyList(), Mockito.any(), Mockito.any(), Mockito.anyMap(), Mockito.anyMap(),
                Mockito.anyString());

        authenticateApiKey(Environment.STAGING);

        assertThat(dataSyncFacade.getDataSyncElementFields(id, Kind.SOURCE))
            .containsExactly(new DataSyncFieldDTO("order_id", "Order id"));
    }

    @Test
    void testAnApiKeyCannotAttachAConnectionOfAnotherEnvironment() {
        long id = createFullyConfigured();

        long sourceId = elementOf(id, Kind.SOURCE).getId();

        authenticateApiKey(Environment.DEVELOPMENT);

        assertThatThrownBy(
            () -> dataSyncFacade.setDataSyncElement(
                id, Kind.SOURCE, "csvFile", 1, "read", Map.of(),
                AutomationDataSyncIntTestConfiguration.STAGING_CONNECTION_ID))
                    .isInstanceOf(AccessDeniedException.class)
                    .hasMessageContaining("STAGING");
        assertThatThrownBy(
            () -> dataSyncFacade.updateDataSyncElement(
                sourceId, Map.of(), AutomationDataSyncIntTestConfiguration.STAGING_CONNECTION_ID))
                    .isInstanceOf(AccessDeniedException.class)
                    .hasMessageContaining("STAGING");

        assertThat(elementOf(id, Kind.SOURCE).getConnectionId()).isEqualTo(1L);
    }

    @Test
    void testAnApiKeyKeepsAConnectionOfAnotherEnvironmentThatIsAlreadySet() {
        long id = createStagingSource();

        long sourceId = elementOf(id, Kind.SOURCE).getId();

        authenticateApiKey(Environment.DEVELOPMENT);

        dataSyncFacade.updateDataSyncElement(
            sourceId, Map.of("delimiter", ";"), AutomationDataSyncIntTestConfiguration.STAGING_CONNECTION_ID);

        Map<String, ?> parameters = elementOf(id, Kind.SOURCE).getParameters();

        assertThat(parameters.get("delimiter")).isEqualTo(";");
    }

    private void authenticateApiKey(Environment environment) {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(
            TestMcpApiKeyAuthentications.getWorkspaceApiKeyAuthentication(environment, workspaceId));
    }

    private long createStagingSource() {
        long id = dataSyncFacade.createDataSync("Staging", null, workspaceId, null)
            .dataSync()
            .getId();

        dataSyncFacade.setDataSyncElement(
            id, Kind.SOURCE, "csvFile", 1, "read", Map.of(),
            AutomationDataSyncIntTestConfiguration.STAGING_CONNECTION_ID);

        return id;
    }

    @Test
    void testGetElementFieldsRefusesAMissingSideAndTheProcessor() {
        long id = dataSyncFacade.createDataSync("Orders", null, workspaceId, null)
            .dataSync()
            .getId();

        assertThatThrownBy(() -> dataSyncFacade.getDataSyncElementFields(id, Kind.SOURCE))
            .isInstanceOf(ConfigurationException.class)
            .hasMessage("Data Sync 'Orders' has no source.");
        assertThatThrownBy(() -> dataSyncFacade.getDataSyncElementFields(id, Kind.DESTINATION))
            .isInstanceOf(ConfigurationException.class)
            .hasMessage("Data Sync 'Orders' has no destination.");
        assertThatThrownBy(() -> dataSyncFacade.getDataSyncElementFields(id, Kind.PROCESSOR))
            .isInstanceOf(IllegalArgumentException.class);

        Mockito.verifyNoInteractions(clusterElementDefinitionFacade);
    }

    @Test
    void testSettingTheSameOperationKeepsProcessor() {
        long id = createFullyConfigured();

        dataSyncFacade.setDataSyncElement(id, Kind.SOURCE, "csvFile", 1, "read", Map.of("delimiter", ";"), 1L);

        assertThat(dataSyncElementRepository.findAllByDataSyncIdOrderByKindAsc(id))
            .extracting(DataSyncElement::getKind)
            .contains(Kind.PROCESSOR);

        dataSyncFacade.setDataSyncElement(id, Kind.DESTINATION, "postgresql", 1, "upsert", Map.of(), 2L);

        assertThat(dataSyncElementRepository.findAllByDataSyncIdOrderByKindAsc(id))
            .extracting(DataSyncElement::getKind)
            .containsExactly(Kind.SOURCE, Kind.DESTINATION);
    }

    @ParameterizedTest
    @CsvSource({
        "SOURCE, jsonFile, 1, read", "SOURCE, csvFile, 2, read", "SOURCE, csvFile, 1, readAll",
        "DESTINATION, jsonFile, 1, insert", "DESTINATION, postgresql, 2, insert", "DESTINATION, postgresql, 1, upsert"
    })
    void testChangingAnOperationRefusesToDeleteAMappingThatWasNotAllowed(
        Kind kind, String componentName, int componentVersion, String operationName) {

        long id = createFullyConfigured();

        setMapping(id, "email");

        assertThatThrownBy(
            () -> dataSyncFacade.setDataSyncElement(
                id, kind, componentName, componentVersion, operationName, Map.of(), null, false))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessageContaining("1 mapped field")
                    .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                        .isEqualTo(DataSyncErrorType.MAPPING_DELETION_NOT_ALLOWED.getErrorKey()));

        assertThat(elementOf(id, Kind.SOURCE).getOperationName()).isEqualTo("read");
        assertThat(elementOf(id, Kind.DESTINATION).getOperationName()).isEqualTo("insert");
        assertThat(getMappedSourceFields(id)).containsExactly("email");
    }

    @Test
    void testChangingAnOperationReportsWhetherItDeletedAMapping() {
        long id = createFullyConfigured();

        setMapping(id, "email");

        DataSyncElementChangeDTO sameOperationChange = dataSyncFacade.setDataSyncElement(
            id, Kind.SOURCE, "csvFile", 1, "read", Map.of("delimiter", ";"), 1L, false);

        assertThat(sameOperationChange.mappingDeleted()).isFalse();
        assertThat(getMappedSourceFields(id)).containsExactly("email");

        DataSyncElementChangeDTO operationChange = dataSyncFacade.setDataSyncElement(
            id, Kind.SOURCE, "jsonFile", 1, "read", Map.of(), 3L, true);

        DataSyncElement changedElement = operationChange.element();

        assertThat(operationChange.mappingDeleted()).isTrue();
        assertThat(changedElement.getComponentName()).isEqualTo("jsonFile");
        assertThat(dataSyncElementRepository.findAllByDataSyncIdOrderByKindAsc(id))
            .extracting(DataSyncElement::getKind)
            .containsExactly(Kind.SOURCE, Kind.DESTINATION);
    }

    @Test
    void testChangingAnOperationDeletesAnEmptyMappingWithoutAsking() {
        long id = createFullyConfigured();

        DataSyncElementChangeDTO operationChange = dataSyncFacade.setDataSyncElement(
            id, Kind.DESTINATION, "postgresql", 1, "upsert", Map.of(), 2L, false);

        assertThat(operationChange.mappingDeleted()).isFalse();
    }

    @Test
    void testChangingAnOperationSeesAMappingThatIsBeingSavedAtTheSameTime() throws Exception {
        long id = createFullyConfigured();

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
            Future<DataSyncElementChangeDTO> change = transactionTemplate.execute(transactionStatus -> {
                setMapping(id, "email");

                Future<DataSyncElementChangeDTO> waitingChange = executorService.submit(
                    () -> dataSyncFacade.setDataSyncElement(
                        id, Kind.SOURCE, "jsonFile", 1, "read", Map.of(), 3L, false));

                assertThatThrownBy(() -> waitingChange.get(1, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);

                return waitingChange;
            });

            assertThatThrownBy(() -> change.get(30, TimeUnit.SECONDS)).cause()
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("1 mapped field");
        }

        assertThat(elementOf(id, Kind.SOURCE).getComponentName()).isEqualTo("csvFile");
        assertThat(getMappedSourceFields(id)).containsExactly("email");
    }

    @Test
    void testUpdatingAMappingWaitsForAnOperationChangeThatDeletesIt() throws Exception {
        long id = createFullyConfigured();

        DataSyncElement processor = elementOf(id, Kind.PROCESSOR);

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
            Future<?> update = transactionTemplate.execute(transactionStatus -> {
                dataSyncFacade.setDataSyncElement(id, Kind.SOURCE, "jsonFile", 1, "read", Map.of(), 3L, false);

                Future<?> waitingUpdate = executorService.submit(
                    () -> dataSyncFacade.updateDataSyncElement(
                        processor.getId(), Map.of("mappings", List.of(mapping("email"))), null));

                assertThatThrownBy(() -> waitingUpdate.get(1, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);

                return waitingUpdate;
            });

            assertThatThrownBy(() -> update.get(30, TimeUnit.SECONDS)).cause()
                .isInstanceOf(IllegalArgumentException.class);
        }

        assertThat(dataSyncElementRepository.findAllByDataSyncIdOrderByKindAsc(id))
            .extracting(DataSyncElement::getKind)
            .containsExactly(Kind.SOURCE, Kind.DESTINATION);
    }

    @Test
    void testUpdateElementParametersReplacesWholeMap() {
        long id = createFullyConfigured();

        DataSyncElement source = elementOf(id, Kind.SOURCE);

        dataSyncFacade.updateDataSyncElement(source.getId(), Map.of("path", "/tmp/a.csv"), 5L);

        DataSyncElement reloaded = elementOf(id, Kind.SOURCE);

        @SuppressWarnings("unchecked")
        Map<String, Object> parameters = (Map<String, Object>) reloaded.getParameters();

        assertThat(parameters).containsOnlyKeys("path");
        assertThat(reloaded.getConnectionId()).isEqualTo(5L);
        assertThat(dataSyncElementRepository.findAllByDataSyncIdOrderByKindAsc(id)).hasSize(3);
    }

    @Test
    void testProcessorMustBeFieldMapper() {
        long id = createFullyConfigured();

        assertThatThrownBy(
            () -> dataSyncFacade.setDataSyncElement(id, Kind.PROCESSOR, "script", 1, "run", Map.of(), null))
                .isInstanceOf(ConfigurationException.class)
                .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(DataSyncErrorType.PROCESSOR_NOT_FIELD_MAPPER.getErrorKey()));
    }

    @Test
    void testUpdateTriggerRewritesDraftTrigger() {
        long id = createFullyConfigured();

        dataSyncFacade.updateDataSyncTrigger(
            id, TriggerType.SCHEDULE, Map.of("expression", "0 9 * * ?", "timezone", "UTC", "frequencyKind", "DAILY"));

        @SuppressWarnings("unchecked")
        Map<String, Object> trigger = ((List<Map<String, Object>>) readDraft(id).get("triggers")).get(0);

        assertThat(trigger).containsEntry("type", "schedule/v1/cron");
    }

    @Test
    void testDeleteKeepsProjectSiblingSyncAndWorkflows() {
        Project project = saveOrdinaryProject("Shared");
        String ordinaryWorkflowId = addOrdinaryWorkflow(project);

        DataSyncDTO doomedDataSyncDTO = dataSyncFacade.createDataSync("Doomed", null, workspaceId, project.getId());
        DataSyncDTO siblingDataSyncDTO = dataSyncFacade.createDataSync("Sibling", null, workspaceId, project.getId());

        long doomedId = doomedDataSyncDTO.dataSync()
            .getId();
        long siblingId = siblingDataSyncDTO.dataSync()
            .getId();

        configure(doomedId);
        configure(siblingId);

        publishProject(project.getId(), null);

        String doomedUuid = String.valueOf(doomedDataSyncDTO.dataSync()
            .getProjectWorkflowUuid());

        List<String> doomedWorkflowIds = projectWorkflowService.getProjectWorkflows(project.getId(), doomedUuid)
            .stream()
            .map(ProjectWorkflow::getWorkflowId)
            .toList();

        List<String> survivingWorkflowIds = projectWorkflowRepository.findAllByProjectId(project.getId())
            .stream()
            .filter(projectWorkflow -> !doomedUuid.equals(String.valueOf(projectWorkflow.getUuid())))
            .map(ProjectWorkflow::getWorkflowId)
            .toList();

        assertThat(doomedWorkflowIds).hasSize(2)
            .contains(doomedDataSyncDTO.draftWorkflowId());
        assertThat(survivingWorkflowIds).hasSize(4)
            .contains(ordinaryWorkflowId, siblingDataSyncDTO.draftWorkflowId());
        assertThat(workflowTestConfigurationService.fetchWorkflowTestConfiguration(
            doomedDataSyncDTO.draftWorkflowId(), Environment.DEVELOPMENT.ordinal())).isPresent();

        dataSyncFacade.deleteDataSync(doomedId);

        assertThat(projectService.fetchProject(project.getId())).isPresent();
        assertThat(dataSyncRepository.findById(doomedId)).isEmpty();
        assertThat(dataSyncElementRepository.findAllByDataSyncIdOrderByKindAsc(doomedId)).isEmpty();
        assertThat(dataSyncRepository.findById(siblingId)).isPresent();
        assertThat(dataSyncElementRepository.findAllByDataSyncIdOrderByKindAsc(siblingId)).hasSize(2);
        assertThat(projectWorkflowRepository.findAllByProjectId(project.getId()))
            .extracting(ProjectWorkflow::getWorkflowId)
            .containsExactlyInAnyOrderElementsOf(survivingWorkflowIds);

        for (String doomedWorkflowId : doomedWorkflowIds) {
            assertThat(workflowCrudRepository.findById(doomedWorkflowId)).isEmpty();

            for (Environment environment : Environment.values()) {
                assertThat(workflowTestConfigurationService.fetchWorkflowTestConfiguration(
                    doomedWorkflowId, environment.ordinal())).isEmpty();
            }
        }

        for (String survivingWorkflowId : survivingWorkflowIds) {
            assertThat(workflowCrudRepository.findById(survivingWorkflowId)).isPresent();
        }

        assertThat(readDraftDataSyncId(siblingId)).isEqualTo(siblingId);
    }

    @Test
    void testDeleteRefusedWhileEnabledInADeployment() {
        long id = createFullyConfigured();
        long projectId = dataSyncFacade.getDataSync(id)
            .projectId();

        publishProject(projectId, null);

        long projectDeploymentId = deploy(projectId, Environment.PRODUCTION);

        addDeploymentWorkflow(projectDeploymentId, publishedWorkflowId(projectId), true);

        assertThatThrownBy(() -> dataSyncFacade.deleteDataSync(id))
            .isInstanceOf(ConfigurationException.class)
            .hasMessage("Data Sync " + id + " cannot be deleted while it is enabled in a deployment")
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(DataSyncErrorType.DATA_SYNC_HAS_DEPLOYMENTS.getErrorKey()));

        assertThat(dataSyncRepository.findById(id)).isPresent();
    }

    @Test
    void testDeleteAllowedOnceDisabledRemovesDisabledDeploymentRow() {
        Project project = saveOrdinaryProject("Deployed");
        String ordinaryWorkflowId = addOrdinaryWorkflow(project);

        DataSyncDTO dataSyncDTO = dataSyncFacade.createDataSync("Sync", null, workspaceId, project.getId());
        long id = dataSyncDTO.dataSync()
            .getId();

        configure(id);

        publishProject(project.getId(), null);

        String publishedOrdinaryWorkflowId = publishedWorkflowId(project.getId(), ordinaryWorkflowId);
        String publishedSyncWorkflowId = projectWorkflowService
            .fetchProjectWorkflow(project.getId(), 1, String.valueOf(dataSyncDTO.dataSync()
                .getProjectWorkflowUuid()))
            .orElseThrow()
            .getWorkflowId();

        long projectDeploymentId = deploy(project.getId(), Environment.PRODUCTION);

        addDeploymentWorkflow(projectDeploymentId, publishedOrdinaryWorkflowId, true);
        addDeploymentWorkflow(projectDeploymentId, publishedSyncWorkflowId, false);

        dataSyncFacade.deleteDataSync(id);

        assertThat(dataSyncRepository.findById(id)).isEmpty();
        assertThat(projectService.fetchProject(project.getId())).isPresent();
        assertThat(projectDeploymentRepository.findById(projectDeploymentId)).isPresent();
        assertThat(projectDeploymentWorkflowRepository.findAllByWorkflowId(publishedSyncWorkflowId)).isEmpty();
        assertThat(projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(projectDeploymentId))
            .extracting(ProjectDeploymentWorkflow::getWorkflowId)
            .containsExactly(publishedOrdinaryWorkflowId);
    }

    @Test
    void testDeleteChecksEveryDeploymentOfAnEnvironment() {
        long id = createFullyConfigured();
        long projectId = dataSyncFacade.getDataSync(id)
            .projectId();

        publishProject(projectId, null);

        String publishedSyncWorkflowId = publishedWorkflowId(projectId);

        long firstProjectDeploymentId = deploy(projectId, Environment.PRODUCTION);

        addDeploymentWorkflow(firstProjectDeploymentId, publishedSyncWorkflowId, false);

        long secondProjectDeploymentId = deploy(projectId, Environment.PRODUCTION);

        addDeploymentWorkflow(secondProjectDeploymentId, publishedSyncWorkflowId, true);

        assertThatThrownBy(() -> dataSyncFacade.deleteDataSync(id))
            .isInstanceOf(ConfigurationException.class)
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(DataSyncErrorType.DATA_SYNC_HAS_DEPLOYMENTS.getErrorKey()));

        assertThat(dataSyncRepository.findById(id)).isPresent();
    }

    @Test
    void testDeleteProjectDataSyncsRemovesTheProjectsRows() {
        Project project = saveOrdinaryProject("Doomed");

        long firstId = dataSyncFacade.createDataSync("First", null, workspaceId, project.getId())
            .dataSync()
            .getId();
        long secondId = dataSyncFacade.createDataSync("Second", null, workspaceId, project.getId())
            .dataSync()
            .getId();

        configure(firstId);

        long otherId = createFullyConfigured();

        int projectWorkflowRowCount = projectWorkflowRepository.findAllByProjectId(project.getId())
            .size();

        dataSyncFacade.deleteProjectDataSyncs(project.getId());

        assertThat(dataSyncRepository.findById(firstId)).isEmpty();
        assertThat(dataSyncRepository.findById(secondId)).isEmpty();
        assertThat(dataSyncElementRepository.findAllByDataSyncIdOrderByKindAsc(firstId)).isEmpty();
        assertThat(dataSyncRepository.findById(otherId)).isPresent();
        assertThat(dataSyncElementRepository.findAllByDataSyncIdOrderByKindAsc(otherId)).hasSize(3);

        assertThat(projectWorkflowRepository.findAllByProjectId(project.getId())).hasSize(projectWorkflowRowCount);
        assertThat(projectService.fetchProject(project.getId())).isPresent();
    }

    @Test
    void testUnfinishedSyncBlocksProjectPublishNamingIt() {
        long withoutSourceProjectId = createOrdersToWarehouse();

        dataSyncFacade.setDataSyncElement(
            projectDataSyncId(withoutSourceProjectId), Kind.DESTINATION, "postgresql", 1, "insert", Map.of(), 2L);

        assertProjectPublishRefused(
            withoutSourceProjectId, DataSyncErrorType.SOURCE_MISSING, "Data Sync 'Orders to warehouse' has no source.");

        long withoutDestinationProjectId = createOrdersToWarehouse();

        dataSyncFacade.setDataSyncElement(
            projectDataSyncId(withoutDestinationProjectId), Kind.SOURCE, "csvFile", 1, "read", Map.of(), 1L);

        assertProjectPublishRefused(
            withoutDestinationProjectId, DataSyncErrorType.DESTINATION_MISSING,
            "Data Sync 'Orders to warehouse' has no destination.");

        long withoutConnectionProjectId = createOrdersToWarehouse();

        long withoutConnectionId = projectDataSyncId(withoutConnectionProjectId);

        dataSyncFacade.setDataSyncElement(withoutConnectionId, Kind.SOURCE, "csvFile", 1, "read", Map.of(), null);
        dataSyncFacade.setDataSyncElement(
            withoutConnectionId, Kind.DESTINATION, "postgresql", 1, "insert", Map.of(), 2L);

        ComponentDefinition csvFile = Mockito.mock(ComponentDefinition.class);

        Mockito.when(csvFile.isConnectionRequired())
            .thenReturn(true);
        Mockito.when(componentDefinitionService.fetchComponentDefinition("csvFile", 1))
            .thenReturn(Optional.of(csvFile));

        assertProjectPublishRefused(
            withoutConnectionProjectId, DataSyncErrorType.ELEMENT_CONNECTION_MISSING,
            "Element SOURCE of Data Sync 'Orders to warehouse' needs a connection.");

        Mockito.when(componentDefinitionService.fetchComponentDefinition("jsonFile", 1))
            .thenReturn(Optional.empty());

        long connectedUnknownComponentProjectId = createOrdersToWarehouse();

        long connectedUnknownComponentId = projectDataSyncId(connectedUnknownComponentProjectId);

        dataSyncFacade.setDataSyncElement(
            connectedUnknownComponentId, Kind.SOURCE, "jsonFile", 1, "read", Map.of(), 3L);
        dataSyncFacade.setDataSyncElement(
            connectedUnknownComponentId, Kind.DESTINATION, "postgresql", 1, "insert", Map.of(), 2L);

        assertProjectPublishRefused(
            connectedUnknownComponentProjectId, DataSyncErrorType.ELEMENT_COMPONENT_MISSING,
            "Element SOURCE of Data Sync 'Orders to warehouse' uses component jsonFile/v1, which is not available.");
        assertThat(dataSyncFacade.isProjectPublishable(connectedUnknownComponentProjectId)).isFalse();

        Mockito.when(componentDefinitionService.fetchComponentDefinition("retired", 2))
            .thenReturn(Optional.empty());

        long unknownComponentProjectId = createOrdersToWarehouse();

        long unknownComponentId = projectDataSyncId(unknownComponentProjectId);

        dataSyncFacade.setDataSyncElement(unknownComponentId, Kind.SOURCE, "retired", 2, "read", Map.of(), null);
        dataSyncFacade.setDataSyncElement(
            unknownComponentId, Kind.DESTINATION, "postgresql", 1, "insert", Map.of(), 2L);

        assertProjectPublishRefused(
            unknownComponentProjectId, DataSyncErrorType.ELEMENT_COMPONENT_MISSING,
            "Element SOURCE of Data Sync 'Orders to warehouse' uses component retired/v2, which is not available.");
        assertThat(dataSyncFacade.isProjectPublishable(unknownComponentProjectId)).isFalse();

        long withoutCronProjectId = createOrdersToWarehouse();

        long withoutCronId = projectDataSyncId(withoutCronProjectId);

        dataSyncFacade.setDataSyncElement(withoutCronId, Kind.SOURCE, "csvFile", 1, "read", Map.of(), 1L);
        dataSyncFacade.setDataSyncElement(withoutCronId, Kind.DESTINATION, "postgresql", 1, "insert", Map.of(), 2L);
        dataSyncFacade.updateDataSyncTrigger(withoutCronId, TriggerType.SCHEDULE, Map.of("timezone", "UTC"));

        assertProjectPublishRefused(
            withoutCronProjectId, DataSyncErrorType.SCHEDULE_EXPRESSION_MISSING,
            "Data Sync 'Orders to warehouse' is scheduled but has no cron expression.");

        dataSyncFacade.updateDataSyncTrigger(
            withoutCronId, TriggerType.SCHEDULE, Map.of("expression", "0 9 * * *", "timezone", "UTC"));

        assertSchedulePublishRefused(withoutCronProjectId, "0 9 * * *");

        dataSyncFacade.updateDataSyncTrigger(
            withoutCronId, TriggerType.SCHEDULE, Map.of("expression", "0 9 * * ?", "timezone", "Zagreb"));

        assertSchedulePublishRefused(withoutCronProjectId, "Unknown timezone 'Zagreb'");

        for (String expression : List.of("0 9 ? * 2-6", "0 9 ? * MON-FRI 2099", "0 9 L * ?")) {
            dataSyncFacade.updateDataSyncTrigger(
                withoutCronId, TriggerType.SCHEDULE, Map.of("expression", expression));

            assertThat(dataSyncFacade.isProjectPublishable(withoutCronProjectId)).isTrue();
        }
    }

    @Test
    void testProjectPublishRegeneratesSyncsInPlace() {
        Project project = saveOrdinaryProject("Mixed");

        addOrdinaryWorkflow(project);

        DataSyncDTO dataSyncDTO = dataSyncFacade.createDataSync("Sync", null, workspaceId, project.getId());
        long id = dataSyncDTO.dataSync()
            .getId();

        dataSyncFacade.setDataSyncElement(id, Kind.SOURCE, "csvFile", 1, "read", Map.of(), 1L);
        dataSyncFacade.setDataSyncElement(id, Kind.DESTINATION, "postgresql", 1, "insert", Map.of(), 2L);

        DataSync dataSync = dataSyncRepository.findById(id)
            .orElseThrow();

        dataSync.setTriggerType(TriggerType.SCHEDULE);
        dataSync.setTriggerParameters(Map.of("expression", "0 9 * * ?"));

        dataSyncRepository.save(dataSync);

        assertThat(firstTrigger(readDraft(id))).doesNotContainEntry("type", "schedule/v1/cron");

        int draftRowCount = projectWorkflowRepository.findAllByProjectId(project.getId())
            .size();

        publishProject(project.getId(), "v1");

        assertThat(projectWorkflowRepository.findAllByProjectId(project.getId())).hasSize(draftRowCount * 2);

        ProjectWorkflow publishedProjectWorkflow = projectWorkflowService
            .fetchProjectWorkflow(project.getId(), 1, String.valueOf(dataSync.getProjectWorkflowUuid()))
            .orElseThrow();

        Map<String, Object> publishedDefinition = JsonUtils.read(
            workflowService.getWorkflow(publishedProjectWorkflow.getWorkflowId())
                .getDefinition(),
            new TypeReference<>() {});

        assertThat(firstTrigger(publishedDefinition)).containsEntry("type", "schedule/v1/cron");
    }

    @Test
    void testPublishMintsVersion() {
        long id = createFullyConfigured();

        int version = publishProject(dataSyncFacade.getDataSync(id)
            .projectId(), "first");

        DataSyncDTO published = dataSyncFacade.getDataSync(id);

        assertThat(version).isEqualTo(2);
        assertThat(published.lastPublishedVersion()).isEqualTo(1);
        assertThat(dataSyncFacade.getDataSyncVersions(id)).extracting(DataSyncVersionDTO::version)
            .containsExactly(2, 1);
    }

    @Test
    void testDeploymentsListAndRunNow() {
        long id = createFullyConfigured();

        long projectId = dataSyncFacade.getDataSync(id)
            .projectId();

        publishProject(projectId, null);

        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setName("deploy");
        projectDeployment.setProjectId(projectId);
        projectDeployment.setProjectVersion(1);
        projectDeployment.setEnvironment(Environment.PRODUCTION);
        projectDeployment.setEnabled(true);

        ProjectDeployment savedProjectDeployment = projectDeploymentRepository.save(projectDeployment);

        ProjectDeploymentWorkflow projectDeploymentWorkflow = new ProjectDeploymentWorkflow();

        projectDeploymentWorkflow.setProjectDeploymentId(savedProjectDeployment.getId());
        projectDeploymentWorkflow.setWorkflowId(publishedWorkflowId(projectId));
        projectDeploymentWorkflow.setEnabled(true);

        projectDeploymentWorkflowRepository.save(projectDeploymentWorkflow);

        List<DataSyncDeploymentDTO> deployments = dataSyncFacade.getDataSyncDeployments(workspaceId);

        assertThat(deployments).singleElement()
            .satisfies(deployment -> {
                assertThat(deployment.dataSyncId()).isEqualTo(id);
                assertThat(deployment.triggerType()).isEqualTo(TriggerType.MANUAL);
                assertThat(deployment.workflowId()).isNotBlank();
            });

        Mockito.when(projectDeploymentFacade.createProjectDeploymentWorkflowJob(
            Mockito.eq(savedProjectDeployment.getId()), Mockito.eq(publishedWorkflowId(projectId))))
            .thenReturn(99L);

        assertThat(dataSyncFacade.runDataSyncDeployment(id, savedProjectDeployment.getId())).isEqualTo(99L);
    }

    @Test
    void testTwoDeploymentsInOneEnvironmentAreBothListed() {
        Project project = saveOrdinaryProject("Shared");
        String ordinaryWorkflowId = addOrdinaryWorkflow(project);

        DataSyncDTO dataSyncDTO = dataSyncFacade.createDataSync("Sync", null, workspaceId, project.getId());
        long id = dataSyncDTO.dataSync()
            .getId();

        configure(id);

        publishProject(project.getId(), null);

        String publishedOrdinaryWorkflowId = publishedWorkflowId(project.getId(), ordinaryWorkflowId);
        String publishedSyncWorkflowId = publishedWorkflowId(project.getId(), dataSyncDTO.draftWorkflowId());

        long firstProjectDeploymentId = deploy(project.getId(), Environment.PRODUCTION);

        addDeploymentWorkflow(firstProjectDeploymentId, publishedOrdinaryWorkflowId, true);
        addDeploymentWorkflow(firstProjectDeploymentId, publishedSyncWorkflowId, true);

        long secondProjectDeploymentId = deploy(project.getId(), Environment.PRODUCTION);

        addDeploymentWorkflow(secondProjectDeploymentId, publishedOrdinaryWorkflowId, true);
        addDeploymentWorkflow(secondProjectDeploymentId, publishedSyncWorkflowId, false);

        List<DataSyncDeploymentDTO> deployments = dataSyncFacade.getDataSyncDeployments(workspaceId);

        assertThat(deployments)
            .extracting(
                DataSyncDeploymentDTO::id, DataSyncDeploymentDTO::dataSyncId, DataSyncDeploymentDTO::projectId,
                DataSyncDeploymentDTO::environmentId, DataSyncDeploymentDTO::workflowId)
            .containsExactlyInAnyOrder(
                tuple(
                    firstProjectDeploymentId, id, project.getId(), Environment.PRODUCTION.ordinal(),
                    publishedSyncWorkflowId),
                tuple(
                    secondProjectDeploymentId, id, project.getId(), Environment.PRODUCTION.ordinal(),
                    publishedSyncWorkflowId));
    }

    @Test
    void testDeploymentsListOnlyVersionsContainingTheSync() {
        Project project = saveOrdinaryProject("Growing");
        String ordinaryWorkflowId = addOrdinaryWorkflow(project);

        publishProject(project.getId(), null);

        DataSyncDTO dataSyncDTO = dataSyncFacade.createDataSync("Sync", null, workspaceId, project.getId());
        long id = dataSyncDTO.dataSync()
            .getId();

        configure(id);

        publishProject(project.getId(), null);

        String secondVersionSyncWorkflowId = versionWorkflowId(
            project.getId(), 2, String.valueOf(dataSyncDTO.dataSync()
                .getProjectWorkflowUuid()));

        long preSyncProjectDeploymentId = deploy(project.getId(), Environment.PRODUCTION, 1);

        addDeploymentWorkflow(
            preSyncProjectDeploymentId, publishedWorkflowId(project.getId(), ordinaryWorkflowId), true);

        long withoutSyncRowProjectDeploymentId = deploy(project.getId(), Environment.STAGING, 2);

        addDeploymentWorkflow(
            withoutSyncRowProjectDeploymentId,
            versionWorkflowId(project.getId(), 2, workflowUuid(project.getId(), ordinaryWorkflowId)), true);

        long syncProjectDeploymentId = deploy(project.getId(), Environment.DEVELOPMENT, 2);

        addDeploymentWorkflow(syncProjectDeploymentId, secondVersionSyncWorkflowId, true);

        assertThat(dataSyncFacade.getDataSyncDeployments(workspaceId))
            .extracting(
                DataSyncDeploymentDTO::id, DataSyncDeploymentDTO::projectVersion, DataSyncDeploymentDTO::workflowId)
            .containsExactly(tuple(syncProjectDeploymentId, 2, secondVersionSyncWorkflowId));
    }

    @Test
    void testDeploymentTriggerTypeIsTheDeployedTrigger() {
        long id = createFullyConfigured();
        long projectId = dataSyncFacade.getDataSync(id)
            .projectId();

        publishProject(projectId, null);

        long manualProjectDeploymentId = deploy(projectId, Environment.PRODUCTION, 1);

        addDeploymentWorkflow(manualProjectDeploymentId, publishedWorkflowId(projectId), true);

        dataSyncFacade.updateDataSyncTrigger(
            id, TriggerType.SCHEDULE, Map.of("expression", "0 9 * * ?", "timezone", "UTC"));

        assertThat(dataSyncFacade.getDataSyncDeployments(workspaceId))
            .extracting(DataSyncDeploymentDTO::id, DataSyncDeploymentDTO::triggerType)
            .containsExactly(tuple(manualProjectDeploymentId, TriggerType.MANUAL));

        publishProject(projectId, null);

        DataSync dataSync = dataSyncRepository.findById(id)
            .orElseThrow();

        long scheduleProjectDeploymentId = deploy(projectId, Environment.PRODUCTION, 2);

        addDeploymentWorkflow(
            scheduleProjectDeploymentId,
            versionWorkflowId(projectId, 2, String.valueOf(dataSync.getProjectWorkflowUuid())), true);

        assertThat(dataSyncFacade.getDataSyncDeployments(workspaceId))
            .extracting(DataSyncDeploymentDTO::id, DataSyncDeploymentDTO::triggerType)
            .containsExactlyInAnyOrder(
                tuple(manualProjectDeploymentId, TriggerType.MANUAL),
                tuple(scheduleProjectDeploymentId, TriggerType.SCHEDULE));
    }

    @Test
    void testRunResolvesTheSyncsWorkflowAmongSeveral() {
        Project project = saveOrdinaryProject("Crowded");
        String ordinaryWorkflowId = addOrdinaryWorkflow(project);

        DataSyncDTO firstDataSyncDTO = dataSyncFacade.createDataSync("First", null, workspaceId, project.getId());
        DataSyncDTO secondDataSyncDTO = dataSyncFacade.createDataSync("Second", null, workspaceId, project.getId());

        long firstId = firstDataSyncDTO.dataSync()
            .getId();
        long secondId = secondDataSyncDTO.dataSync()
            .getId();

        configure(firstId);
        configure(secondId);

        publishProject(project.getId(), null);

        String publishedSecondWorkflowId = publishedWorkflowId(project.getId(), secondDataSyncDTO.draftWorkflowId());

        long projectDeploymentId = deploy(project.getId(), Environment.PRODUCTION);

        addDeploymentWorkflow(projectDeploymentId, publishedWorkflowId(project.getId(), ordinaryWorkflowId), true);
        addDeploymentWorkflow(
            projectDeploymentId, publishedWorkflowId(project.getId(), firstDataSyncDTO.draftWorkflowId()), true);
        addDeploymentWorkflow(projectDeploymentId, publishedSecondWorkflowId, true);

        Mockito.when(projectDeploymentFacade.createProjectDeploymentWorkflowJob(
            Mockito.anyLong(), Mockito.anyString()))
            .thenReturn(99L);

        assertThat(dataSyncFacade.runDataSyncDeployment(secondId, projectDeploymentId)).isEqualTo(99L);

        Mockito.verify(projectDeploymentFacade)
            .createProjectDeploymentWorkflowJob(projectDeploymentId, publishedSecondWorkflowId);
    }

    @Test
    void testRunRefusesForeignDeployment() {
        long id = createFullyConfigured();
        long otherId = createFullyConfigured();

        long otherProjectId = dataSyncFacade.getDataSync(otherId)
            .projectId();

        publishProject(otherProjectId, null);

        long projectDeploymentId = deploy(otherProjectId, Environment.PRODUCTION);

        addDeploymentWorkflow(projectDeploymentId, publishedWorkflowId(otherProjectId), true);

        assertRunRefused(
            id, projectDeploymentId, DataSyncErrorType.DEPLOYMENT_NOT_OWNED,
            "Deployment " + projectDeploymentId + " does not deploy Data Sync 'Sync'");
    }

    @Test
    void testRunRefusesDeploymentPinnedBeforeTheSync() {
        Project project = saveOrdinaryProject("Growing");
        String ordinaryWorkflowId = addOrdinaryWorkflow(project);

        publishProject(project.getId(), null);

        long id = dataSyncFacade.createDataSync("Late", null, workspaceId, project.getId())
            .dataSync()
            .getId();

        configure(id);

        publishProject(project.getId(), null);

        long projectDeploymentId = deploy(project.getId(), Environment.PRODUCTION, 1);

        addDeploymentWorkflow(projectDeploymentId, publishedWorkflowId(project.getId(), ordinaryWorkflowId), true);

        assertRunRefused(
            id, projectDeploymentId, DataSyncErrorType.DEPLOYMENT_NOT_OWNED,
            "Deployment " + projectDeploymentId + " does not deploy Data Sync 'Late'");
    }

    @Test
    void testRunRefusesDisabledDeployment() {
        long id = createFullyConfigured();
        long projectId = dataSyncFacade.getDataSync(id)
            .projectId();

        publishProject(projectId, null);

        long projectDeploymentId = deploy(projectId, Environment.PRODUCTION);

        addDeploymentWorkflow(projectDeploymentId, publishedWorkflowId(projectId), true);

        ProjectDeployment projectDeployment = projectDeploymentRepository.findById(projectDeploymentId)
            .orElseThrow();

        projectDeployment.setEnabled(false);

        projectDeploymentRepository.save(projectDeployment);

        assertRunRefused(
            id, projectDeploymentId, DataSyncErrorType.DEPLOYMENT_DISABLED,
            "Deployment " + projectDeploymentId + " is disabled");
    }

    @Test
    void testRunRefusesDisabledSyncRow() {
        long id = createFullyConfigured();
        long projectId = dataSyncFacade.getDataSync(id)
            .projectId();

        publishProject(projectId, null);

        long projectDeploymentId = deploy(projectId, Environment.PRODUCTION);

        addDeploymentWorkflow(projectDeploymentId, publishedWorkflowId(projectId), false);

        assertRunRefused(
            id, projectDeploymentId, DataSyncErrorType.DEPLOYMENT_DISABLED,
            "Data Sync 'Sync' is disabled in deployment " + projectDeploymentId);
    }

    @Test
    void testRunIsCalledOutsideATransaction() {
        long id = createFullyConfigured();
        long projectId = dataSyncFacade.getDataSync(id)
            .projectId();

        publishProject(projectId, null);

        long projectDeploymentId = deploy(projectId, Environment.PRODUCTION);

        addDeploymentWorkflow(projectDeploymentId, publishedWorkflowId(projectId), true);

        AtomicReference<Boolean> transactionActive = new AtomicReference<>();

        Mockito.when(projectDeploymentFacade.createProjectDeploymentWorkflowJob(
            Mockito.anyLong(), Mockito.anyString()))
            .thenAnswer(invocation -> {
                transactionActive.set(TransactionSynchronizationManager.isActualTransactionActive());

                return 99L;
            });

        dataSyncFacade.runDataSyncDeployment(id, projectDeploymentId);

        assertThat(transactionActive.get()).isFalse();
    }

    @Test
    void testExportDocumentShape() {
        long id = createFullyConfigured();

        dataSyncFacade.updateDataSync(id, "Orders", "nightly");
        dataSyncFacade.updateDataSyncTrigger(
            id, TriggerType.SCHEDULE, Map.of("expression", "0 0 6 * * ?", "timezone", "UTC"));

        String json = dataSyncFacade.exportDataSync(id);

        Map<String, Object> document = JsonUtils.read(json, new TypeReference<>() {});

        assertThat(json).contains("\n")
            .doesNotContain("connectionId")
            .doesNotContain("connection");
        assertThat(document).containsOnlyKeys(
            "exportVersion", "name", "title", "description", "triggerType", "triggerParameters", "elements");
        assertThat(document).containsEntry("exportVersion", 1)
            .containsEntry("name", "sync")
            .containsEntry("title", "Orders")
            .containsEntry("description", "nightly")
            .containsEntry("triggerType", "SCHEDULE")
            .containsEntry("triggerParameters", Map.of("expression", "0 0 6 * * ?", "timezone", "UTC"));

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> elements = (List<Map<String, Object>>) document.get("elements");

        assertThat(elements)
            .extracting(
                element -> element.get("kind"), element -> element.get("componentName"),
                element -> element.get("componentVersion"), element -> element.get("operationName"))
            .containsExactly(
                tuple("SOURCE", "csvFile", 1, "read"), tuple("DESTINATION", "postgresql", 1, "insert"),
                tuple(
                    "PROCESSOR", DataSyncElement.PROCESSOR_COMPONENT_NAME, DataSyncElement.PROCESSOR_COMPONENT_VERSION,
                    DataSyncElement.PROCESSOR_OPERATION_NAME));
        assertThat(elements.get(0)).containsOnlyKeys(
            "kind", "componentName", "componentVersion", "operationName", "parameters")
            .containsEntry("parameters", Map.of("delimiter", ","));
    }

    @Test
    void testImportRecreatesWithoutConnections() {
        long sourceId = createFullyConfigured();

        String json = dataSyncFacade.exportDataSync(sourceId);

        DataSyncDTO importedDataSyncDTO = dataSyncFacade.importDataSync(workspaceId, json, null);

        DataSync importedDataSync = importedDataSyncDTO.dataSync();
        long importedId = importedDataSync.getId();

        assertThat(importedId).isNotEqualTo(sourceId);
        assertThat(importedDataSync.getName()).isEqualTo("sync-2");
        assertThat(importedDataSync.getTitle()).isEqualTo("Sync");
        assertThat(importedDataSyncDTO.projectId()).isNotEqualTo(dataSyncFacade.getDataSync(sourceId)
            .projectId());
        assertThat(importedDataSync.getWorkspaceId()).isEqualTo(projectService.getProject(
            importedDataSyncDTO.projectId())
            .getWorkspaceId());
        assertThat(dataSyncElementRepository.findAllByDataSyncIdOrderByKindAsc(importedId))
            .extracting(DataSyncElement::getKind, DataSyncElement::getComponentName, DataSyncElement::getConnectionId)
            .containsExactly(
                tuple(Kind.SOURCE, "csvFile", null), tuple(Kind.DESTINATION, "postgresql", null),
                tuple(Kind.PROCESSOR, DataSyncElement.PROCESSOR_COMPONENT_NAME, null));
        assertThat(readDraftDataSyncId(importedId)).isEqualTo(importedId);

        @SuppressWarnings("unchecked")
        Map<String, Object> clusterElements = (Map<String, Object>) ((List<Map<String, Object>>) readDraft(importedId)
            .get("tasks")).get(0)
                .get("clusterElements");

        assertThat(clusterElements).containsKeys("source", "destination");

        ComponentDefinition csvFile = Mockito.mock(ComponentDefinition.class);

        Mockito.when(csvFile.isConnectionRequired())
            .thenReturn(true);
        Mockito.when(componentDefinitionService.fetchComponentDefinition("csvFile", 1))
            .thenReturn(Optional.of(csvFile));

        assertProjectPublishRefused(
            importedDataSyncDTO.projectId(), DataSyncErrorType.ELEMENT_CONNECTION_MISSING,
            "Element SOURCE of Data Sync 'Sync' needs a connection.");
    }

    @Test
    void testImportIntoExistingProject() {
        Project project = saveOrdinaryProject("Target");

        DataSyncDTO importedDataSyncDTO = dataSyncFacade.importDataSync(
            workspaceId, exportDocument(1, List.of()), project.getId());

        assertThat(importedDataSyncDTO.projectId()).isEqualTo(project.getId());
        assertThat(importedDataSyncDTO.dataSync()
            .getName()).isEqualTo("imported");
        assertThat(importedDataSyncDTO.dataSync()
            .getWorkspaceId()).isEqualTo(workspaceId);
    }

    @Test
    void testImportRejectsNonFieldMapperProcessor() {
        String json = exportDocument(
            1,
            List.of(exportedElement("PROCESSOR", "script", 1, "run"), exportedElement("SOURCE", "csvFile", 1, "read")));

        assertThatThrownBy(() -> dataSyncFacade.importDataSync(workspaceId, json, null))
            .isInstanceOf(ConfigurationException.class)
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(DataSyncErrorType.PROCESSOR_NOT_FIELD_MAPPER.getErrorKey()));
        assertThat(dataSyncRepository.count()).isZero();
        assertThat(projectService.getProjects(null, null, null, null, null, workspaceId)).isEmpty();
    }

    @Test
    void testImportRejectsUnsupportedExportVersion() {
        String json = exportDocument(2, List.of());

        assertThatThrownBy(() -> dataSyncFacade.importDataSync(workspaceId, json, null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("exportVersion");
        assertThat(dataSyncRepository.count()).isZero();
    }

    @Test
    void testCopyProjectDataSyncsKeepsConnections() {
        long sourceId = createFullyConfigured();

        dataSyncFacade.updateDataSyncTrigger(
            sourceId, TriggerType.SCHEDULE, Map.of("expression", "0 0 6 * * ?", "timezone", "UTC"));

        long sourceProjectId = dataSyncFacade.getDataSync(sourceId)
            .projectId();

        Project targetProject = saveOrdinaryProject("Duplicate");

        List<DataSyncDTO> copiedDataSyncDTOs = dataSyncFacade.copyProjectDataSyncs(
            sourceProjectId, targetProject.getId(), workspaceId);

        assertThat(copiedDataSyncDTOs).hasSize(1);

        DataSyncDTO copiedDataSyncDTO = copiedDataSyncDTOs.get(0);

        DataSync copiedDataSync = copiedDataSyncDTO.dataSync();
        long copiedId = copiedDataSync.getId();

        assertThat(copiedId).isNotEqualTo(sourceId);
        assertThat(copiedDataSync.getName()).isEqualTo("sync-2");
        assertThat(copiedDataSync.getTitle()).isEqualTo("Sync");
        assertThat(copiedDataSync.getTriggerType()).isEqualTo(TriggerType.SCHEDULE);
        assertThat(copiedDataSyncDTO.projectId()).isEqualTo(targetProject.getId());
        assertThat(dataSyncElementRepository.findAllByDataSyncIdOrderByKindAsc(copiedId))
            .extracting(DataSyncElement::getKind, DataSyncElement::getComponentName, DataSyncElement::getConnectionId)
            .containsExactly(
                tuple(Kind.SOURCE, "csvFile", 1L), tuple(Kind.DESTINATION, "postgresql", 2L),
                tuple(Kind.PROCESSOR, DataSyncElement.PROCESSOR_COMPONENT_NAME, null));

        ProjectWorkflow copiedProjectWorkflow = projectWorkflowService
            .fetchProjectWorkflow(
                targetProject.getId(), targetProject.getLastProjectVersion(),
                String.valueOf(copiedDataSync.getProjectWorkflowUuid()))
            .orElseThrow();

        assertThat(copiedProjectWorkflow.getType()).isEqualTo(ProjectWorkflowType.DATA_SYNC);
        assertThat(copiedProjectWorkflow.getWorkflowId()).isEqualTo(copiedDataSyncDTO.draftWorkflowId())
            .isNotEqualTo(dataSyncFacade.getDataSync(sourceId)
                .draftWorkflowId());
        assertThat(readDraftDataSyncId(copiedId)).isEqualTo(copiedId);
        assertThat(firstTrigger(readDraft(copiedId))).containsEntry("type", "schedule/v1/cron");
        assertThat(testConnections(copiedDataSyncDTO.draftWorkflowId(), Environment.DEVELOPMENT))
            .extracting(
                WorkflowTestConfigurationConnection::getWorkflowConnectionKey,
                WorkflowTestConfigurationConnection::getConnectionId)
            .contains(
                tuple(DataSyncWorkflowUtils.nodeName(Kind.SOURCE), 1L),
                tuple(DataSyncWorkflowUtils.nodeName(Kind.DESTINATION), 2L));
    }

    @Test
    void testCopyFromProjectOfAnotherWorkspaceIsRefused() {
        Workspace otherWorkspace = workspaceRepository.save(new Workspace("other"));

        long sourceProjectId = dataSyncFacade.createDataSync("Foreign", null, otherWorkspace.getId(), null)
            .projectId();

        Project targetProject = saveOrdinaryProject("Target");

        assertThatThrownBy(
            () -> dataSyncFacade.copyProjectDataSyncs(sourceProjectId, targetProject.getId(), workspaceId))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(dataSyncRepository.count()).isEqualTo(1);
    }

    @Test
    void testUpdateFromExportUpsertsByKind() {
        long id = createFullyConfigured();

        Map<String, Object> document = Map.of(
            "exportVersion", 1,
            "name", "sync",
            "title", "Renamed",
            "description", "pulled",
            "triggerType", "SCHEDULE",
            "triggerParameters", Map.of("expression", "0 0 6 * * ?", "timezone", "UTC"),
            "elements", List.of(
                exportedElement("SOURCE", "csvFile", 1, "read", Map.of("delimiter", ";")),
                exportedElement("DESTINATION", "mysql", 1, "insert", Map.of())));

        DataSyncDTO updatedDataSyncDTO = dataSyncFacade.updateDataSyncFromExport(id, JsonUtils.write(document));

        DataSync updatedDataSync = updatedDataSyncDTO.dataSync();

        assertThat(updatedDataSync.getId()).isEqualTo(id);
        assertThat(updatedDataSync.getTitle()).isEqualTo("Renamed");
        assertThat(updatedDataSync.getDescription()).isEqualTo("pulled");
        assertThat(updatedDataSync.getTriggerType()).isEqualTo(TriggerType.SCHEDULE);
        assertThat(dataSyncElementRepository.findAllByDataSyncIdOrderByKindAsc(id))
            .extracting(DataSyncElement::getKind, DataSyncElement::getComponentName, DataSyncElement::getConnectionId)
            .containsExactly(tuple(Kind.SOURCE, "csvFile", 1L), tuple(Kind.DESTINATION, "mysql", null));
        assertThat(elementOf(id, Kind.SOURCE).getParameters()).isEqualTo(Map.of("delimiter", ";"));
        assertThat(firstTrigger(readDraft(id))).containsEntry("type", "schedule/v1/cron");
        assertThat(testConnections(updatedDataSyncDTO.draftWorkflowId(), Environment.DEVELOPMENT))
            .extracting(
                WorkflowTestConfigurationConnection::getWorkflowConnectionKey,
                WorkflowTestConfigurationConnection::getConnectionId)
            .containsExactly(tuple(DataSyncWorkflowUtils.nodeName(Kind.SOURCE), 1L));
    }

    @Test
    void testUpdateFromExportWithoutElementsIsRejected() {
        long id = createFullyConfigured();

        String json = JsonUtils.write(
            Map.of("exportVersion", 1, "name", "sync", "title", "Renamed", "triggerType", "MANUAL"));

        assertThatThrownBy(() -> dataSyncFacade.updateDataSyncFromExport(id, json))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("elements");
        assertThat(dataSyncElementRepository.findAllByDataSyncIdOrderByKindAsc(id))
            .extracting(DataSyncElement::getKind, DataSyncElement::getConnectionId)
            .containsExactly(tuple(Kind.SOURCE, 1L), tuple(Kind.DESTINATION, 2L), tuple(Kind.PROCESSOR, null));
        assertThat(dataSyncRepository.findById(id)
            .orElseThrow()
            .getTitle()).isEqualTo("Sync");
    }

    @Test
    void testUpdateFromExportWithMalformedElementIsRejected() {
        long id = createFullyConfigured();

        List<Object> malformedElements = List.of(
            Collections.singletonList(null), List.of("source"), List.of(List.of()));

        for (Object elements : malformedElements) {
            String json = JsonUtils.write(
                Map.of("exportVersion", 1, "name", "sync", "title", "Renamed", "triggerType", "MANUAL", "elements",
                    elements));

            assertThatThrownBy(() -> dataSyncFacade.updateDataSyncFromExport(id, json))
                .as(json)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("elements");
        }

        assertThat(dataSyncElementRepository.findAllByDataSyncIdOrderByKindAsc(id))
            .extracting(DataSyncElement::getKind, DataSyncElement::getConnectionId)
            .containsExactly(tuple(Kind.SOURCE, 1L), tuple(Kind.DESTINATION, 2L), tuple(Kind.PROCESSOR, null));
        assertThat(dataSyncRepository.findById(id)
            .orElseThrow()
            .getTitle()).isEqualTo("Sync");
    }

    @Test
    void testImportOfMalformedDocumentCreatesNothing() {
        String json = JsonUtils.write(Map.of("exportVersion", 1, "title", "Imported", "triggerType", "MANUAL"));

        assertThatThrownBy(() -> dataSyncFacade.importDataSync(workspaceId, json, null))
            .isInstanceOf(IllegalArgumentException.class);

        assertThat(dataSyncRepository.count()).isZero();
        assertThat(projectService.getProjects(null, null, null, null, null, workspaceId)).isEmpty();
    }

    private static String exportDocument(int exportVersion, List<Map<String, Object>> elements) {
        return JsonUtils.write(
            Map.of(
                "exportVersion", exportVersion,
                "name", "imported",
                "title", "Imported",
                "triggerType", "MANUAL",
                "elements", elements));
    }

    private static Map<String, Object> exportedElement(
        String kind, String componentName, int componentVersion, String operationName) {

        return exportedElement(kind, componentName, componentVersion, operationName, Map.of());
    }

    private static Map<String, Object> exportedElement(
        String kind, String componentName, int componentVersion, String operationName, Map<String, Object> parameters) {

        return Map.of(
            "kind", kind, "componentName", componentName, "componentVersion", componentVersion, "operationName",
            operationName, "parameters", parameters);
    }

    private void assertRunRefused(long id, long projectDeploymentId, DataSyncErrorType errorType, String message) {
        assertThatThrownBy(() -> dataSyncFacade.runDataSyncDeployment(id, projectDeploymentId))
            .isInstanceOf(ConfigurationException.class)
            .hasMessage(message)
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(errorType.getErrorKey()));

        Mockito.verifyNoInteractions(projectDeploymentFacade);
    }

    private void mockFieldOptions(List<Option> options) {
        Mockito.when(
            clusterElementDefinitionFacade.executeOptions(
                Mockito.anyString(), Mockito.anyInt(), Mockito.anyString(), Mockito.anyString(), Mockito.anyMap(),
                Mockito.anyMap(), Mockito.anyList(), Mockito.any(), Mockito.any(), Mockito.anyMap(), Mockito.anyMap(),
                Mockito.anyString()))
            .thenReturn(options);
    }

    private void deleteDataSyncBeforeProjectIdsAreRead(long id, ExecutorService executorService) {
        Mockito.doAnswer(invocation -> {
            Future<?> deletion = executorService.submit(() -> dataSyncFacade.deleteDataSync(id));

            deletion.get(30, TimeUnit.SECONDS);

            return invocation.callRealMethod();
        })
            .doCallRealMethod()
            .when(dataSyncService)
            .getProjectIds(Mockito.anyCollection());
    }

    private long dataSyncId(DataSyncDTO dataSyncDTO) {
        DataSync dataSync = dataSyncDTO.dataSync();

        return dataSync.getId();
    }

    private long createFullyConfigured() {
        DataSyncDTO dataSyncDTO = dataSyncFacade.createDataSync("Sync", null, workspaceId, null);
        long id = dataSyncDTO.dataSync()
            .getId();

        dataSyncFacade.setDataSyncElement(id, Kind.SOURCE, "csvFile", 1, "read", Map.of("delimiter", ","), 1L);
        dataSyncFacade.setDataSyncElement(id, Kind.DESTINATION, "postgresql", 1, "insert", Map.of(), 2L);
        dataSyncFacade.setDataSyncElement(
            id, Kind.PROCESSOR, DataSyncElement.PROCESSOR_COMPONENT_NAME, DataSyncElement.PROCESSOR_COMPONENT_VERSION,
            DataSyncElement.PROCESSOR_OPERATION_NAME, Map.of("mappings", List.of()), null);

        return id;
    }

    private void setMapping(long id, String sourceField) {
        dataSyncFacade.setDataSyncElement(
            id, Kind.PROCESSOR, DataSyncElement.PROCESSOR_COMPONENT_NAME, DataSyncElement.PROCESSOR_COMPONENT_VERSION,
            DataSyncElement.PROCESSOR_OPERATION_NAME, Map.of("mappings", List.of(mapping(sourceField))), null);
    }

    private static Map<String, String> mapping(String sourceField) {
        return Map.of("sourceField", sourceField, "destinationField", sourceField);
    }

    private List<Object> getMappedSourceFields(long id) {
        Map<String, ?> parameters = elementOf(id, Kind.PROCESSOR).getParameters();

        List<?> mappings = (List<?>) parameters.get("mappings");

        return mappings.stream()
            .<Object>map(mapping -> ((Map<?, ?>) mapping).get("sourceField"))
            .toList();
    }

    private void configure(long id) {
        dataSyncFacade.setDataSyncElement(id, Kind.SOURCE, "csvFile", 1, "read", Map.of(), 1L);
        dataSyncFacade.setDataSyncElement(id, Kind.DESTINATION, "postgresql", 1, "insert", Map.of(), 2L);
    }

    private long deploy(long projectId, Environment environment) {
        return deploy(projectId, environment, 1);
    }

    private long deploy(long projectId, Environment environment, int projectVersion) {
        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setName("deploy");
        projectDeployment.setProjectId(projectId);
        projectDeployment.setProjectVersion(projectVersion);
        projectDeployment.setEnvironment(environment);
        projectDeployment.setEnabled(true);

        ProjectDeployment savedProjectDeployment = projectDeploymentRepository.save(projectDeployment);

        return savedProjectDeployment.getId();
    }

    private void addDeploymentWorkflow(long projectDeploymentId, String workflowId, boolean enabled) {
        ProjectDeploymentWorkflow projectDeploymentWorkflow = new ProjectDeploymentWorkflow();

        projectDeploymentWorkflow.setProjectDeploymentId(projectDeploymentId);
        projectDeploymentWorkflow.setWorkflowId(workflowId);
        projectDeploymentWorkflow.setEnabled(enabled);

        projectDeploymentWorkflowRepository.save(projectDeploymentWorkflow);
    }

    private String publishedWorkflowId(long projectId, String draftWorkflowId) {
        List<ProjectWorkflow> projectWorkflows = projectWorkflowRepository.findAllByProjectId(projectId);

        ProjectWorkflow draftProjectWorkflow = projectWorkflows.stream()
            .filter(projectWorkflow -> draftWorkflowId.equals(projectWorkflow.getWorkflowId()))
            .findFirst()
            .orElseThrow();

        return projectWorkflows.stream()
            .filter(projectWorkflow -> projectWorkflow.getProjectVersion() == 1)
            .filter(projectWorkflow -> Objects.equals(projectWorkflow.getUuid(), draftProjectWorkflow.getUuid()))
            .findFirst()
            .orElseThrow()
            .getWorkflowId();
    }

    private String workflowUuid(long projectId, String workflowId) {
        return projectWorkflowRepository.findAllByProjectId(projectId)
            .stream()
            .filter(projectWorkflow -> workflowId.equals(projectWorkflow.getWorkflowId()))
            .findFirst()
            .orElseThrow()
            .getUuidAsString();
    }

    private String versionWorkflowId(long projectId, int projectVersion, String workflowUuid) {
        return projectWorkflowService.fetchProjectWorkflow(projectId, projectVersion, workflowUuid)
            .orElseThrow()
            .getWorkflowId();
    }

    private long createOrdersToWarehouse() {
        return dataSyncFacade.createDataSync("Orders to warehouse", null, workspaceId, null)
            .projectId();
    }

    private long projectDataSyncId(long projectId) {
        return dataSyncFacade.getDataSyncs(workspaceId)
            .stream()
            .filter(dataSyncDTO -> dataSyncDTO.projectId() == projectId)
            .findFirst()
            .orElseThrow()
            .dataSync()
            .getId();
    }

    private void assertSchedulePublishRefused(long projectId, String reason) {
        assertThatThrownBy(() -> dataSyncFacade.prepareProjectPublish(projectId))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(DataSyncErrorType.SCHEDULE_EXPRESSION_INVALID.getErrorKey()))
            .hasMessageContaining("Data Sync 'Orders to warehouse'")
            .hasMessageContaining(reason)
            .hasNoCause();
        assertThat(dataSyncFacade.isProjectPublishable(projectId)).isFalse();
    }

    private void assertProjectPublishRefused(long projectId, DataSyncErrorType errorType, String message) {
        assertThatThrownBy(() -> publishProject(projectId, "v1"))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining(message)
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(errorType.getErrorKey()));

        assertThat(projectService.getProject(projectId)
            .getLastPublishedProjectVersion()).isNull();
    }

    private int publishProject(long projectId, String description) {
        int oldProjectVersion = projectService.getProject(projectId)
            .getLastProjectVersion();

        List<ProjectWorkflow> oldProjectWorkflows = projectWorkflowService.getProjectWorkflows(
            projectId, oldProjectVersion);

        int newProjectVersion = projectService.publishProject(projectId, description, false);

        for (ProjectWorkflow oldProjectWorkflow : oldProjectWorkflows) {
            String oldWorkflowId = oldProjectWorkflow.getWorkflowId();

            Workflow duplicatedWorkflow = workflowService.duplicateWorkflow(oldWorkflowId);

            oldProjectWorkflow.setProjectVersion(newProjectVersion);
            oldProjectWorkflow.setWorkflowId(duplicatedWorkflow.getId());

            projectWorkflowService.publishWorkflow(projectId, oldProjectVersion, oldWorkflowId, oldProjectWorkflow);
        }

        return newProjectVersion;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> firstTrigger(Map<String, Object> definition) {
        return ((List<Map<String, Object>>) definition.get("triggers")).get(0);
    }

    private Project saveOrdinaryProject(String name) {
        Project project = new Project();

        project.setName(name);
        project.setWorkspaceId(workspaceId);

        return projectService.create(project);
    }

    private Project saveCodeProject(String name) {
        Project project = saveOrdinaryProject(name);

        Mockito.when(projectCodeWorkflowInfoSupplier.fetchCodeWorkflowInfo(project.getId()))
            .thenReturn(Optional.of(new CodeWorkflowInfo("javascript")));

        return project;
    }

    private String addOrdinaryWorkflow(Project project) {
        Workflow workflow = workflowService.create(
            JsonUtils.write(Map.of("label", "ordinary", "tasks", List.of())), Workflow.Format.JSON,
            Workflow.SourceType.JDBC);

        projectWorkflowService.addWorkflow(project.getId(), project.getLastProjectVersion(), workflow.getId());

        return workflow.getId();
    }

    private DataSyncElement elementOf(long id, Kind kind) {
        return dataSyncElementRepository.findAllByDataSyncIdOrderByKindAsc(id)
            .stream()
            .filter(element -> element.getKind() == kind)
            .findFirst()
            .orElseThrow();
    }

    private List<WorkflowTestConfigurationConnection> testConnections(String workflowId, Environment environment) {
        return workflowTestConfigurationService.fetchWorkflowTestConfiguration(workflowId, environment.ordinal())
            .map(WorkflowTestConfiguration::getConnections)
            .orElse(List.of());
    }

    private Map<String, Object> readDraft(long id) {
        String draftWorkflowId = dataSyncFacade.getDataSync(id)
            .draftWorkflowId();

        return JsonUtils.read(workflowService.getWorkflow(draftWorkflowId)
            .getDefinition(), new TypeReference<>() {});
    }

    private long readDraftDataSyncId(long id) {
        @SuppressWarnings("unchecked")
        Map<String, Object> metadata = (Map<String, Object>) readDraft(id).get("metadata");

        return ((Number) metadata.get(DataSyncWorkflowUtils.METADATA_DATA_SYNC_ID)).longValue();
    }

    private String publishedWorkflowId(long projectId) {
        return projectWorkflowService.getProjectWorkflowIds(projectId, 1)
            .get(0);
    }

    @Nested
    @ContextConfiguration(classes = PreAuthorizeEnforcement.MethodSecurityConfiguration.class)
    class PreAuthorizeEnforcement {

        private static final String ADMIN = "admin";
        private static final String ALLOWED = "allowed";
        private static final String DENIED = "denied";

        private static final String DATA_SYNC = "DataSync";
        private static final String DATA_SYNC_ELEMENT = "DataSyncElement";
        private static final String PROJECT = "Project";
        private static final String WORKSPACE = "Workspace";

        private static final String DATA_SYNC_CREATE = "DATA_SYNC_CREATE";
        private static final String DATA_SYNC_DELETE = "DATA_SYNC_DELETE";
        private static final String DATA_SYNC_EDIT = "DATA_SYNC_EDIT";
        private static final String DATA_SYNC_PUBLISH = "DATA_SYNC_PUBLISH";
        private static final String DATA_SYNC_VIEW = "DATA_SYNC_VIEW";
        private static final String PROJECT_DELETE = "PROJECT_DELETE";
        private static final String WORKFLOW_CREATE = "WORKFLOW_CREATE";
        private static final String WORKFLOW_VIEW = "WORKFLOW_VIEW";

        private static final List<String> SCOPES = List.of(
            DATA_SYNC_CREATE, DATA_SYNC_DELETE, DATA_SYNC_EDIT, DATA_SYNC_PUBLISH, DATA_SYNC_VIEW, PROJECT_DELETE,
            WORKFLOW_CREATE, WORKFLOW_VIEW);

        private final Map<String, Set<Grant>> grants = new HashMap<>();

        @Autowired
        private DataSyncToolCallbacksFactory dataSyncToolCallbacksFactory;

        @Autowired
        private PermissionService permissionService;

        @Autowired
        private ProjectFacade projectFacade;

        @MockitoBean
        private ApplicationProperties applicationProperties;

        @MockitoBean
        private CategoryService categoryService;

        @MockitoBean
        private ComponentDefinitionHelper componentDefinitionHelper;

        @MockitoBean
        private PreBuiltTemplateService preBuiltTemplateService;

        @MockitoBean
        private ProjectVersionWorkflowChangeFacade projectVersionWorkflowChangeFacade;

        @MockitoBean
        private ProjectWorkflowFacade projectWorkflowFacade;

        @MockitoBean
        private SharedTemplateFileStorage sharedTemplateFileStorage;

        @MockitoBean
        private SharedTemplateService sharedTemplateService;

        @MockitoBean
        private TagService tagService;

        @BeforeEach
        void beforeEach() {
            Mockito.reset(permissionService);

            Mockito.when(permissionService.hasResourceScope(Mockito.any(), Mockito.anyString(), Mockito.anyString()))
                .thenAnswer(invocation -> isGranted(
                    invocation.getArgument(0), invocation.getArgument(1), invocation.getArgument(2)));

            runAs(ADMIN);
        }

        @AfterEach
        void afterEach() {
            SecurityContextHolder.clearContext();
        }

        @Test
        void testCreateDataSyncWithoutProjectRequiresCreateOnTheWorkspace() {
            DataSyncDTO dataSyncDTO = assertGated(
                () -> dataSyncFacade.createDataSync("Sync", null, workspaceId, null),
                workspaceGrant(DATA_SYNC_CREATE));

            assertThat(dataSyncRepository.findAll()).extracting(DataSync::getId)
                .containsExactly(dataSyncDTO.dataSync()
                    .getId());
        }

        @Test
        void testCreateDataSyncInProjectAlsoRequiresWorkflowCreateOnTheProject() {
            Project project = saveOrdinaryProject("Target");

            DataSyncDTO dataSyncDTO = assertGated(
                () -> dataSyncFacade.createDataSync("Sync", null, workspaceId, project.getId()),
                workspaceGrant(DATA_SYNC_CREATE), projectGrant(project.getId(), WORKFLOW_CREATE));

            assertThat(dataSyncDTO.projectId()).isEqualTo(project.getId());
            assertThat(dataSyncRepository.count()).isEqualTo(1);
        }

        @Test
        void testUpdateDataSyncRequiresEdit() {
            long id = createFullyConfigured();

            DataSyncDTO dataSyncDTO = assertGated(
                () -> dataSyncFacade.updateDataSync(id, "Renamed", null), dataSyncGrant(id, DATA_SYNC_EDIT));

            assertThat(dataSyncDTO.dataSync()
                .getTitle()).isEqualTo("Renamed");
        }

        @Test
        void testDeleteDataSyncRequiresDelete() {
            long id = createFullyConfigured();

            assertGated(
                () -> {
                    dataSyncFacade.deleteDataSync(id);

                    return null;
                },
                dataSyncGrant(id, DATA_SYNC_DELETE));

            assertThat(dataSyncRepository.findById(id)).isEmpty();
        }

        @Test
        void testToolsReportADeniedUserAndChangeNothing() {
            long id = createFullyConfigured();

            grants.put(DENIED, Set.of(dataSyncGrant(id, DATA_SYNC_VIEW)));

            runAs(DENIED);

            String result = dataSyncToolCallbacksFactory.writeToolCallbacks()
                .stream()
                .filter(toolCallback -> "deleteDataSync".equals(
                    toolCallback.getToolDefinition()
                        .name()))
                .findFirst()
                .orElseThrow()
                .call("{\"dataSyncId\": %d}".formatted(id));

            assertThat(result).contains("error", "permission");
            assertThat(dataSyncRepository.findById(id)).isPresent();
        }

        @Test
        void testGetDataSyncRequiresView() {
            long id = createFullyConfigured();

            DataSyncDTO dataSyncDTO = assertGated(
                () -> dataSyncFacade.getDataSync(id), dataSyncGrant(id, DATA_SYNC_VIEW));

            assertThat(dataSyncDTO.dataSync()
                .getId()).isEqualTo(id);
        }

        @Test
        void testGetDataSyncElementFieldsRequiresView() {
            long id = createFullyConfigured();

            mockFieldOptions(List.of(new Option(ComponentDsl.option("Order id", "order_id"))));

            List<DataSyncFieldDTO> fields = assertGated(
                () -> dataSyncFacade.getDataSyncElementFields(id, Kind.SOURCE), dataSyncGrant(id, DATA_SYNC_VIEW));

            assertThat(fields).extracting(DataSyncFieldDTO::name)
                .containsExactly("order_id");
        }

        @Test
        void testGetDataSyncsRequiresViewOnTheWorkspace() {
            long id = createFullyConfigured();

            List<DataSyncDTO> dataSyncDTOs = assertGated(
                () -> dataSyncFacade.getDataSyncs(workspaceId), workspaceGrant(DATA_SYNC_VIEW));

            assertThat(dataSyncDTOs).extracting(dataSyncDTO -> dataSyncDTO.dataSync()
                .getId())
                .containsExactly(id);
        }

        @Test
        void testUpdateDataSyncTriggerRequiresEdit() {
            long id = createFullyConfigured();

            assertGated(
                () -> {
                    dataSyncFacade.updateDataSyncTrigger(
                        id, TriggerType.SCHEDULE, Map.of("expression", "0 9 * * ?"));

                    return null;
                },
                dataSyncGrant(id, DATA_SYNC_EDIT));

            assertThat(dataSyncRepository.findById(id)
                .map(DataSync::getTriggerType)).contains(TriggerType.SCHEDULE);
        }

        @Test
        void testSetDataSyncElementRequiresEdit() {
            long id = dataSyncFacade.createDataSync("Sync", null, workspaceId, null)
                .dataSync()
                .getId();

            DataSyncElement dataSyncElement = assertGated(
                () -> dataSyncFacade.setDataSyncElement(id, Kind.SOURCE, "csvFile", 1, "read", Map.of(), 1L),
                dataSyncGrant(id, DATA_SYNC_EDIT));

            assertThat(elementOf(id, Kind.SOURCE).getId()).isEqualTo(dataSyncElement.getId());
        }

        @Test
        void testChangingADataSyncElementRequiresEdit() {
            long id = createFullyConfigured();

            DataSyncElementChangeDTO dataSyncElementChangeDTO = assertGated(
                () -> dataSyncFacade.setDataSyncElement(id, Kind.SOURCE, "csvFile", 1, "read", Map.of(), 1L, false),
                dataSyncGrant(id, DATA_SYNC_EDIT));

            assertThat(dataSyncElementChangeDTO.mappingDeleted()).isFalse();
        }

        @Test
        void testUpdateDataSyncElementRequiresEditOnTheElement() {
            long id = createFullyConfigured();

            long elementId = elementOf(id, Kind.SOURCE).getId();

            assertGated(
                () -> {
                    dataSyncFacade.updateDataSyncElement(elementId, Map.of("delimiter", ";"), 1L);

                    return null;
                },
                elementGrant(elementId, DATA_SYNC_EDIT));

            assertThat(elementOf(id, Kind.SOURCE).getParameters()).isEqualTo(Map.of("delimiter", ";"));
        }

        @Test
        void testGetDataSyncVersionsRequiresView() {
            long id = createFullyConfigured();

            List<DataSyncVersionDTO> dataSyncVersionDTOs = assertGated(
                () -> dataSyncFacade.getDataSyncVersions(id), dataSyncGrant(id, DATA_SYNC_VIEW));

            assertThat(dataSyncVersionDTOs).extracting(DataSyncVersionDTO::version)
                .containsExactly(1);
        }

        @Test
        void testGetDataSyncDeploymentsRequiresViewOnTheWorkspace() {
            long id = createFullyConfigured();
            long projectId = dataSyncFacade.getDataSync(id)
                .projectId();

            publishProject(projectId, null);

            long projectDeploymentId = deploy(projectId, Environment.PRODUCTION);

            addDeploymentWorkflow(projectDeploymentId, publishedWorkflowId(projectId), true);

            List<DataSyncDeploymentDTO> dataSyncDeploymentDTOs = assertGated(
                () -> dataSyncFacade.getDataSyncDeployments(workspaceId), workspaceGrant(DATA_SYNC_VIEW));

            assertThat(dataSyncDeploymentDTOs).extracting(DataSyncDeploymentDTO::dataSyncId)
                .containsExactly(id);
        }

        @Test
        void testRunDataSyncDeploymentRequiresEdit() {
            long id = createFullyConfigured();
            long projectId = dataSyncFacade.getDataSync(id)
                .projectId();

            publishProject(projectId, null);

            long projectDeploymentId = deploy(projectId, Environment.PRODUCTION);

            addDeploymentWorkflow(projectDeploymentId, publishedWorkflowId(projectId), true);

            Mockito.when(projectDeploymentFacade.createProjectDeploymentWorkflowJob(
                Mockito.eq(projectDeploymentId), Mockito.eq(publishedWorkflowId(projectId))))
                .thenReturn(99L);

            long jobId = assertGated(
                () -> dataSyncFacade.runDataSyncDeployment(id, projectDeploymentId),
                dataSyncGrant(id, DATA_SYNC_EDIT));

            assertThat(jobId).isEqualTo(99L);
        }

        @Test
        void testPrepareProjectPublishRequiresPublishOnTheProject() {
            long id = createFullyConfigured();
            long projectId = dataSyncFacade.getDataSync(id)
                .projectId();

            assertGated(
                () -> {
                    dataSyncFacade.prepareProjectPublish(projectId);

                    return null;
                },
                projectGrant(projectId, DATA_SYNC_PUBLISH));
        }

        @Test
        void testIsProjectPublishableRequiresWorkflowViewOnTheProject() {
            long id = createFullyConfigured();
            long projectId = dataSyncFacade.getDataSync(id)
                .projectId();

            boolean publishable = assertGated(
                () -> dataSyncFacade.isProjectPublishable(projectId), projectGrant(projectId, WORKFLOW_VIEW));

            assertThat(publishable).isTrue();
        }

        @Test
        void testDeleteProjectDataSyncsRequiresProjectDeleteOnTheProject() {
            long id = createFullyConfigured();
            long projectId = dataSyncFacade.getDataSync(id)
                .projectId();

            assertGated(
                () -> {
                    dataSyncFacade.deleteProjectDataSyncs(projectId);

                    return null;
                },
                projectGrant(projectId, PROJECT_DELETE));

            assertThat(dataSyncRepository.findById(id)).isEmpty();
        }

        @Test
        void testExportDataSyncRequiresView() {
            long id = createFullyConfigured();

            String json = assertGated(() -> dataSyncFacade.exportDataSync(id), dataSyncGrant(id, DATA_SYNC_VIEW));

            assertThat(json).contains("\"exportVersion\"");
        }

        @Test
        void testImportDataSyncRequiresCreateOnTheWorkspaceAndWorkflowCreateOnTheProject() {
            String json = dataSyncFacade.exportDataSync(createFullyConfigured());

            Project project = saveOrdinaryProject("Target");

            DataSyncDTO dataSyncDTO = assertGated(
                () -> dataSyncFacade.importDataSync(workspaceId, json, project.getId()),
                workspaceGrant(DATA_SYNC_CREATE), projectGrant(project.getId(), WORKFLOW_CREATE));

            assertThat(dataSyncDTO.projectId()).isEqualTo(project.getId());
            assertThat(dataSyncRepository.count()).isEqualTo(2);
        }

        @Test
        void testCopyProjectDataSyncsRequiresCreateOnTheWorkspaceAndWorkflowCreateOnTheTargetProject() {
            long id = createFullyConfigured();
            long sourceProjectId = dataSyncFacade.getDataSync(id)
                .projectId();

            Project targetProject = saveOrdinaryProject("Duplicate");

            List<DataSyncDTO> dataSyncDTOs = assertGated(
                () -> dataSyncFacade.copyProjectDataSyncs(sourceProjectId, targetProject.getId(), workspaceId),
                workspaceGrant(DATA_SYNC_CREATE), projectGrant(targetProject.getId(), WORKFLOW_CREATE));

            assertThat(dataSyncDTOs).extracting(DataSyncDTO::projectId)
                .containsExactly(targetProject.getId());
            assertThat(dataSyncRepository.count()).isEqualTo(2);
        }

        @Test
        void testUpdateDataSyncFromExportRequiresEdit() {
            long id = createFullyConfigured();

            String json = JsonUtils.write(
                Map.of(
                    "exportVersion", 1, "name", "sync", "title", "Pulled", "triggerType", "MANUAL",
                    "elements", List.of(
                        exportedElement("SOURCE", "csvFile", 1, "read", Map.of()),
                        exportedElement("DESTINATION", "postgresql", 1, "insert", Map.of()))));

            DataSyncDTO dataSyncDTO = assertGated(
                () -> dataSyncFacade.updateDataSyncFromExport(id, json), dataSyncGrant(id, DATA_SYNC_EDIT));

            assertThat(dataSyncDTO.dataSync()
                .getTitle()).isEqualTo("Pulled");
        }

        @Test
        void testProjectPublishNeedsDataSyncPublishOnlyWhenTheProjectHasDataSyncs() {
            Project ordinaryProject = saveOrdinaryProject("Ordinary");

            addOrdinaryWorkflow(ordinaryProject);

            long id = createFullyConfigured();
            long dataSyncProjectId = dataSyncFacade.getDataSync(id)
                .projectId();

            DataSync dataSync = dataSyncRepository.findById(id)
                .orElseThrow();

            dataSync.setTriggerType(TriggerType.SCHEDULE);
            dataSync.setTriggerParameters(Map.of("expression", "0 9 * * ?"));

            dataSyncRepository.save(dataSync);

            grants.put(DENIED, Set.of());

            runAs(DENIED);

            assertThat(publishProject(ordinaryProject.getId(), "v1")).isEqualTo(2);

            assertThatThrownBy(() -> publishProject(dataSyncProjectId, "v1"))
                .isInstanceOf(AccessDeniedException.class);

            assertThat(projectService.getProject(dataSyncProjectId)
                .getLastPublishedProjectVersion()).isNull();

            grants.put(ALLOWED, Set.of(projectGrant(dataSyncProjectId, DATA_SYNC_PUBLISH)));

            runAs(ALLOWED);

            assertThat(publishProject(dataSyncProjectId, "v1")).isEqualTo(2);

            ProjectWorkflow publishedProjectWorkflow = projectWorkflowService
                .fetchProjectWorkflow(dataSyncProjectId, 1, String.valueOf(dataSync.getProjectWorkflowUuid()))
                .orElseThrow();

            Workflow publishedWorkflow = workflowService.getWorkflow(publishedProjectWorkflow.getWorkflowId());

            Map<String, Object> publishedDefinition = JsonUtils.read(
                publishedWorkflow.getDefinition(), new TypeReference<>() {});

            assertThat(firstTrigger(publishedDefinition)).containsEntry("type", "schedule/v1/cron");
        }

        @Test
        void testProjectFacadePublishKeepsTheDraftConnectedAndTheVersionFixed() {
            long id = createFullyConfigured();

            DataSyncDTO draftDataSyncDTO = dataSyncFacade.getDataSync(id);

            projectFacade.publishProject(draftDataSyncDTO.projectId(), "v1", false);

            DataSyncDTO publishedDataSyncDTO = dataSyncFacade.getDataSync(id);

            assertThat(publishedDataSyncDTO.lastPublishedVersion()).isEqualTo(1);
            assertThat(testConnections(publishedDataSyncDTO.draftWorkflowId(), Environment.DEVELOPMENT))
                .extracting(WorkflowTestConfigurationConnection::getConnectionId)
                .contains(1L);

            String publishedWorkflowId = publishedWorkflowId(publishedDataSyncDTO.projectId());

            String publishedDefinition = workflowService.getWorkflow(publishedWorkflowId)
                .getDefinition();

            dataSyncFacade.setDataSyncElement(
                id, Kind.SOURCE, "csvFile", 1, "read", Map.of("delimiter", "changed"), 1L);

            assertThat(workflowService.getWorkflow(publishedWorkflowId)
                .getDefinition()).isEqualTo(publishedDefinition)
                    .doesNotContain("changed");
            assertThat(workflowService.getWorkflow(publishedDataSyncDTO.draftWorkflowId())
                .getDefinition()).contains("changed");
        }

        @Test
        void testDeleteProjectRemovesItsDataSyncs() {
            Project project = saveOrdinaryProject("Doomed");

            long id = dataSyncFacade.createDataSync("First", null, workspaceId, project.getId())
                .dataSync()
                .getId();

            configure(id);

            long otherId = createFullyConfigured();

            assertGated(
                () -> {
                    projectFacade.deleteProject(project.getId());

                    return null;
                },
                projectGrant(project.getId(), PROJECT_DELETE));

            assertThat(projectService.fetchProject(project.getId())).isEmpty();
            assertThat(dataSyncRepository.findById(id)).isEmpty();
            assertThat(dataSyncElementRepository.findAllByDataSyncIdOrderByKindAsc(id)).isEmpty();
            assertThat(dataSyncRepository.findById(otherId)).isPresent();
        }

        private <T> T assertGated(Callable<T> callable, Grant... requiredGrants) {
            for (Grant missingGrant : requiredGrants) {
                grants.put(DENIED, deniedGrants(missingGrant, requiredGrants));

                runAs(DENIED);

                assertThatThrownBy(callable::call).isInstanceOf(AccessDeniedException.class);
            }

            grants.put(ALLOWED, Set.of(requiredGrants));

            runAs(ALLOWED);

            try {
                return callable.call();
            } catch (Exception exception) {
                throw new AssertionError("Expected the allowed principal to pass the gate", exception);
            } finally {
                runAs(ADMIN);
            }
        }

        private boolean isGranted(Serializable id, String resourceType, String scope) {
            SecurityContext securityContext = SecurityContextHolder.getContext();

            Authentication authentication = securityContext.getAuthentication();

            if (authentication == null) {
                return false;
            }

            String login = authentication.getName();

            if (ADMIN.equals(login)) {
                return true;
            }

            Set<Grant> principalGrants = grants.getOrDefault(login, Set.of());

            return principalGrants.contains(new Grant(((Number) id).longValue(), resourceType, scope));
        }

        private Grant workspaceGrant(String scope) {
            return new Grant(workspaceId, WORKSPACE, scope);
        }

        private static Set<Grant> deniedGrants(Grant missingGrant, Grant... requiredGrants) {
            Set<Grant> deniedGrants = new HashSet<>();

            for (Grant requiredGrant : requiredGrants) {
                for (String scope : SCOPES) {
                    deniedGrants.add(new Grant(requiredGrant.id(), requiredGrant.resourceType(), scope));
                }
            }

            deniedGrants.remove(missingGrant);
            deniedGrants.add(new Grant(missingGrant.id() + 1, missingGrant.resourceType(), missingGrant.scope()));

            return deniedGrants;
        }

        private static Grant dataSyncGrant(long id, String scope) {
            return new Grant(id, DATA_SYNC, scope);
        }

        private static Grant elementGrant(long id, String scope) {
            return new Grant(id, DATA_SYNC_ELEMENT, scope);
        }

        private static Grant projectGrant(long id, String scope) {
            return new Grant(id, PROJECT, scope);
        }

        private static void runAs(String login) {
            SecurityContext securityContext = SecurityContextHolder.getContext();

            securityContext.setAuthentication(new UsernamePasswordAuthenticationToken(login, "n/a", List.of()));
        }

        private record Grant(long id, String resourceType, String scope) {
        }

        @EnableMethodSecurity
        @ImportAutoConfiguration(AutomationMethodSecurityConfiguration.class)
        @Import({
            ProjectFacadeImpl.class, ProjectVisibilityFilter.class
        })
        static class MethodSecurityConfiguration {

            @Bean("permissionService")
            PermissionService permissionService() {
                return Mockito.mock(PermissionService.class);
            }
        }
    }
}
