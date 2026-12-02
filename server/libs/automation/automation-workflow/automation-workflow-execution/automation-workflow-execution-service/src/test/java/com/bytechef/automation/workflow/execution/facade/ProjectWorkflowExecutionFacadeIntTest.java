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

package com.bytechef.automation.workflow.execution.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.converter.StringToWorkflowTaskConverter;
import com.bytechef.atlas.configuration.converter.WorkflowTaskToStringConverter;
import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.configuration.service.WorkflowServiceImpl;
import com.bytechef.atlas.execution.domain.Context;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.repository.JobRepository;
import com.bytechef.atlas.execution.repository.jdbc.JdbcJobRepository;
import com.bytechef.atlas.execution.repository.jdbc.JdbcTaskExecutionRepository;
import com.bytechef.atlas.execution.repository.jdbc.converter.StringToWebhooksConverter;
import com.bytechef.atlas.execution.repository.jdbc.converter.WebhooksToStringConverter;
import com.bytechef.atlas.execution.service.ContextService;
import com.bytechef.atlas.execution.service.ContextServiceImpl;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.JobServiceImpl;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.execution.service.TaskExecutionServiceImpl;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.atlas.file.storage.TaskFileStorageImpl;
import com.bytechef.automation.configuration.callback.ProjectCallback;
import com.bytechef.automation.configuration.callback.ProjectWorkflowCallback;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.dto.ProjectWorkflowDTO;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.ownership.ProjectDeploymentOwner;
import com.bytechef.automation.configuration.ownership.ProjectDeploymentOwnerContributor;
import com.bytechef.automation.configuration.ownership.ProjectOwner;
import com.bytechef.automation.configuration.ownership.ProjectOwnerContributor;
import com.bytechef.automation.configuration.repository.ProjectWorkflowRepository;
import com.bytechef.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.automation.configuration.security.EmbeddedResourceResolver;
import com.bytechef.automation.configuration.security.ProjectVisibilityPolicy;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentServiceImpl;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectServiceImpl;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.service.ProjectWorkflowServiceImpl;
import com.bytechef.automation.workflow.execution.dto.WorkflowExecutionDTO;
import com.bytechef.automation.workflow.execution.dto.WorkflowExecutionSource;
import com.bytechef.cache.config.CacheConfiguration;
import com.bytechef.commons.data.jdbc.converter.ExecutionErrorToStringConverter;
import com.bytechef.commons.data.jdbc.converter.FileEntryToStringConverter;
import com.bytechef.commons.data.jdbc.converter.MapWrapperToStringConverter;
import com.bytechef.commons.data.jdbc.converter.StringToExecutionErrorConverter;
import com.bytechef.commons.data.jdbc.converter.StringToFileEntryConverter;
import com.bytechef.commons.data.jdbc.converter.StringToMapWrapperConverter;
import com.bytechef.commons.data.jdbc.converter.StringToTypedValueConverter;
import com.bytechef.commons.data.jdbc.converter.TypedValueToStringConverter;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.evaluator.SpelEvaluator;
import com.bytechef.exception.NotFoundException;
import com.bytechef.file.storage.base64.service.Base64FileStorageService;
import com.bytechef.jackson.config.JacksonConfiguration;
import com.bytechef.liquibase.config.LiquibaseConfiguration;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.configuration.service.EnvironmentServiceImpl;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.platform.file.storage.TriggerFileStorage;
import com.bytechef.platform.security.domain.ResourceVisibilityPolicyRegistry;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.domain.TriggerExecution;
import com.bytechef.platform.workflow.execution.dto.FocusPathElementDTO;
import com.bytechef.platform.workflow.execution.dto.JobDTO;
import com.bytechef.platform.workflow.execution.dto.TaskExecutionChildrenPageDTO;
import com.bytechef.platform.workflow.execution.dto.TaskExecutionDTO;
import com.bytechef.platform.workflow.execution.dto.TriggerExecutionDTO;
import com.bytechef.platform.workflow.execution.repository.WorkflowExecutionRowRepositoryImpl;
import com.bytechef.platform.workflow.execution.repository.converter.JobResumeIdToStringConverter;
import com.bytechef.platform.workflow.execution.repository.converter.StringToJobResumeIdConverter;
import com.bytechef.platform.workflow.execution.repository.converter.StringToWorkflowExecutionIdConverter;
import com.bytechef.platform.workflow.execution.repository.converter.StringToWorkflowTriggerConverter;
import com.bytechef.platform.workflow.execution.repository.converter.WorkflowExecutionIdToStringConverter;
import com.bytechef.platform.workflow.execution.repository.converter.WorkflowTriggerToStringConverter;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.platform.workflow.execution.service.PrincipalJobServiceImpl;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionServiceImpl;
import com.bytechef.platform.workflow.execution.service.WorkflowExecutionRowServiceImpl;
import com.bytechef.platform.workflow.task.dispatcher.service.TaskDispatcherDefinitionService;
import com.bytechef.test.config.jdbc.AbstractIntTestJdbcConfiguration;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * Runs {@link ProjectWorkflowExecutionFacadeImpl} over the real job, task execution, context, principal job, project,
 * project deployment, project workflow and workflow services backed by Postgres. Only the component/task-dispatcher
 * registries, the trigger file storage, {@link ProjectFacade} and the embedded deployment owner contributor (normally
 * supplied by the embedded module) are test doubles. {@link JobService}, {@link TaskExecutionService} and
 * {@link ProjectDeploymentService} are spies over the real beans: they count calls for the cases that pin how often the
 * facade hits the database, and stub the "missing row" cases that foreign keys make impossible to arrange.
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = ProjectWorkflowExecutionFacadeIntTest.ProjectWorkflowExecutionFacadeIntTestConfiguration.class,
    properties = "bytechef.workflow.repository.jdbc.enabled=true")
@Transactional
class ProjectWorkflowExecutionFacadeIntTest {

    private static final String WORKFLOW_DEFINITION = """
        {
          "label": "Test Workflow",
          "tasks": [
            {"name": "task", "type": "myComponent/v1/myAction", "parameters": {"evaluated": true}}
          ]
        }
        """;

    private static final String TRIGGER_WORKFLOW_DEFINITION = """
        {
          "label": "Trigger Workflow",
          "triggers": [
            {"name": "trigger_1", "type": "webhook/v1/newRequest", "parameters": {}},
            {"name": "trigger_2", "type": "webhook/v1/newRequest", "parameters": {}}
          ],
          "tasks": [
            {"name": "task", "type": "myComponent/v1/myAction", "parameters": {"evaluated": true}}
          ]
        }
        """;

    @MockitoBean
    private ComponentDefinitionService componentDefinitionService;

    @Autowired
    private ContextService contextService;

    @Autowired
    private OwnedIds embeddedProjectDeploymentIds;

    @Autowired
    private OwnedIds embeddedAutomationProjectIds;

    @Autowired
    private OwnedIds mcpProjectDeploymentIds;

    @MockitoBean
    private EmbeddedResourceResolver embeddedResourceResolver;

    @Autowired
    private ProjectWorkflowExecutionFacade facade;

    @Autowired
    private JdbcJobRepository jobRepository;

    @MockitoSpyBean
    private JobService jobService;

    @MockitoBean
    private PermissionService permissionService;

    @Autowired
    private PrincipalJobService principalJobService;

    @MockitoSpyBean
    private ProjectDeploymentService projectDeploymentService;

    @MockitoBean
    private ProjectFacade projectFacade;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private ProjectWorkflowRepository projectWorkflowRepository;

    @MockitoSpyBean
    private ProjectWorkflowService projectWorkflowService;

    @MockitoBean
    private TaskDispatcherDefinitionService taskDispatcherDefinitionService;

    @Autowired
    private JdbcTaskExecutionRepository taskExecutionRepository;

    @MockitoSpyBean
    private TaskExecutionService taskExecutionService;

    @Autowired
    private TaskFileStorage taskFileStorage;

    @Autowired
    private TriggerExecutionService triggerExecutionService;

    @MockitoBean
    private TriggerFileStorage triggerFileStorage;

    @Autowired
    private WorkflowService workflowService;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    private Workspace workspace;

    @BeforeEach
    void beforeEach() {
        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

        when(componentDefinition.getTitle()).thenReturn("Title");
        when(componentDefinition.getIcon()).thenReturn("icon");
        when(componentDefinitionService.hasComponentDefinition(anyString(), any())).thenReturn(true);
        when(componentDefinitionService.getComponentDefinition(anyString(), any())).thenReturn(componentDefinition);
        when(projectFacade.getWorkspaceProjectWorkflows(anyLong())).thenReturn(List.of());
        when(permissionService.hasResourceScope(any(), anyString(), anyString())).thenReturn(true);
        when(permissionService.hasWorkflowScope(anyString(), anyString())).thenReturn(true);

        workspace = workspaceRepository.save(new Workspace("execution-workspace"));
    }

    @AfterEach
    void afterEach() {
        embeddedAutomationProjectIds.clear();
        embeddedProjectDeploymentIds.clear();
        mcpProjectDeploymentIds.clear();
    }

    @Test
    void testToTaskExecutionDTODoesNotLoadTaskDataForList() {
        Job job = saveJob(createWorkflowId(createProject(workspace)), null);
        TaskExecution taskExecution = saveTaskExecutionWithData(job, null);

        TaskExecutionDTO taskExecutionDTO = getFacadeTarget().toTaskExecutionDTO(taskExecution, null, false);

        assertThat(taskExecutionDTO.input()).isNull();
        assertThat(taskExecutionDTO.output()).isNull();

        verify(taskExecutionService, never()).getTaskExecution(anyLong());
    }

    @Test
    void testToTaskExecutionDTOLoadsTaskDataForDetail() {
        Job job = saveJob(createWorkflowId(createProject(workspace)), null);
        TaskExecution taskExecution = saveTaskExecutionWithData(job, null);

        TaskExecutionDTO taskExecutionDTO = getFacadeTarget().toTaskExecutionDTO(taskExecution, null, true);

        assertThat(taskExecutionDTO.input()).isEqualTo(Map.of("evaluated", true));
        assertThat(taskExecutionDTO.output()).isEqualTo("output-value");
    }

    @Test
    void testARunOpensAfterTheComponentOfAStepWasDeleted() {
        when(componentDefinitionService.hasComponentDefinition(anyString(), any())).thenReturn(false);
        when(taskDispatcherDefinitionService.fetchTaskDispatcherDefinition(anyString(), any()))
            .thenReturn(Optional.empty());

        Job job = saveJob(createWorkflowId(createProject(workspace)), null);
        TaskExecution taskExecution = saveTaskExecutionWithData(job, null);

        TaskExecutionDTO taskExecutionDTO = facade.getWorkflowExecutionTaskExecution(
            getId(job), getId(taskExecution));

        WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(taskExecution.getType());

        assertThat(taskExecutionDTO.title()).isEqualTo(workflowNodeType.name());
        assertThat(taskExecutionDTO.icon()).isNull();
        assertThat(taskExecutionDTO.output()).isEqualTo("output-value");
    }

    @Test
    void testGetWorkflowExecutionTaskExecutionLoadsTaskData() {
        Job job = saveJob(createWorkflowId(createProject(workspace)), null);
        TaskExecution taskExecution = saveTaskExecutionWithData(job, null);

        TaskExecutionDTO taskExecutionDTO = facade.getWorkflowExecutionTaskExecution(
            getId(job), getId(taskExecution));

        assertThat(taskExecutionDTO.input()).isEqualTo(Map.of("evaluated", true));
        assertThat(taskExecutionDTO.output()).isEqualTo("output-value");
    }

    @Test
    void testGetWorkflowExecutionTaskExecutionKeepsFormulaThatFailsToEvaluateAsInput() {
        Job job = saveJob(createWorkflowId(createProject(workspace)), null);
        TaskExecution taskExecution = saveTaskExecutionWithData(
            job, Map.of("folderName", "=substring(${anthropic_1.dateOfInvoice}, 5, 7)"),
            Map.of("anthropic_1", Map.of("dateOfInvoice", "")));

        TaskExecutionDTO taskExecutionDTO = facade.getWorkflowExecutionTaskExecution(
            getId(job), getId(taskExecution));

        assertThat(taskExecutionDTO.input())
            .isEqualTo(Map.of("folderName", "=substring(${anthropic_1.dateOfInvoice}, 5, 7)"));
        assertThat(taskExecutionDTO.output()).isEqualTo("output-value");
    }

    @Test
    void testGetWorkflowExecutionTaskExecutionWithoutDetailsScopeOmitsTaskData() {
        Job job = saveJob(createWorkflowId(createProject(workspace)), null);
        TaskExecution taskExecution = saveTaskExecutionWithData(job, null);

        when(permissionService.hasResourceScope(getId(job), "Job", "EXECUTION_DETAILS_VIEW")).thenReturn(false);

        TaskExecutionDTO taskExecutionDTO = facade.getWorkflowExecutionTaskExecution(
            getId(job), getId(taskExecution));

        assertThat(taskExecutionDTO.id()).isEqualTo(getId(taskExecution));
        assertThat(taskExecutionDTO.input()).isNull();
        assertThat(taskExecutionDTO.output()).isNull();
        assertThat(taskExecutionDTO.error()).isNull();
    }

    @Test
    void testGetWorkflowExecutionTaskExecutionAttachesShallowChildJob() {
        String workflowId = createWorkflowId(createProject(workspace));

        Job job = saveJob(workflowId, null);
        TaskExecution taskExecution = saveTaskExecutionWithData(job, null);

        Job childJob = new Job();

        childJob.setInputs(Map.of("input", "value"));
        childJob.setLabel("Subflow");
        childJob.setParentTaskExecutionId(taskExecution.getId());
        childJob.setStatus(Job.Status.COMPLETED);
        childJob.setWorkflowId(workflowId);

        childJob = jobRepository.save(childJob);

        saveTaskExecution(childJob, null);

        TaskExecutionDTO taskExecutionDTO = facade.getWorkflowExecutionTaskExecution(
            getId(job), getId(taskExecution));

        JobDTO childJobDTO = Objects.requireNonNull(taskExecutionDTO.childJob());

        assertThat(childJobDTO.id()).isEqualTo(childJob.getId());
        assertThat(childJobDTO.label()).isEqualTo("Subflow");
        assertThat(childJobDTO.status()).isEqualTo(Job.Status.COMPLETED);
        assertThat(childJobDTO.inputs()).isEmpty();
        assertThat(childJobDTO.taskExecutions()).isEmpty();

        verify(jobService, never()).getChildJobIds(anyLong());
    }

    @Test
    void testGetWorkflowExecutionTaskExecutionWithoutChildJob() {
        Job job = saveJob(createWorkflowId(createProject(workspace)), null);
        TaskExecution taskExecution = saveTaskExecutionWithData(job, null);

        TaskExecutionDTO taskExecutionDTO = facade.getWorkflowExecutionTaskExecution(
            getId(job), getId(taskExecution));

        assertThat(taskExecutionDTO.childJob()).isNull();
    }

    @Test
    void testGetWorkflowExecutionTaskExecutionAcceptsTaskInDescendantJob() {
        String workflowId = createWorkflowId(createProject(workspace));

        Job rootJob = saveJob(workflowId, null);
        TaskExecution parentTaskExecution = saveTaskExecution(rootJob, null);
        Job childJob = saveJob(workflowId, parentTaskExecution.getId());
        TaskExecution taskExecution = saveTaskExecutionWithData(childJob, null);

        TaskExecutionDTO taskExecutionDTO = facade.getWorkflowExecutionTaskExecution(
            getId(rootJob), getId(taskExecution));

        assertThat(taskExecutionDTO.input()).isEqualTo(Map.of("evaluated", true));
    }

    @Test
    void testGetWorkflowExecutionTaskExecutionChildrenAcceptsTaskInDescendantJob() {
        String workflowId = createWorkflowId(createProject(workspace));

        Job rootJob = saveJob(workflowId, null);
        TaskExecution parentTaskExecution = saveTaskExecution(rootJob, null);
        Job childJob = saveJob(workflowId, parentTaskExecution.getId());
        TaskExecution taskExecution = saveTaskExecution(childJob, null);

        TaskExecutionChildrenPageDTO taskExecutionChildrenPageDTO = facade.getWorkflowExecutionTaskExecutionChildren(
            getId(rootJob), getId(taskExecution), 0, 50);

        assertThat(taskExecutionChildrenPageDTO.number()).isZero();
        assertThat(taskExecutionChildrenPageDTO.size()).isEqualTo(50);
    }

    @Test
    void testGetWorkflowExecutionTaskExecutionRejectsTaskFromAnotherWorkflowExecution() {
        String workflowId = createWorkflowId(createProject(workspace));

        Job job = saveJob(workflowId, null);
        TaskExecution taskExecution = saveTaskExecution(job, null);
        Job otherJob = saveJob(workflowId, null);

        assertThatThrownBy(() -> facade.getWorkflowExecutionTaskExecution(getId(otherJob), getId(taskExecution)))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void testGetSubflowJobTaskExecutionsSkipsTaskLoadWhenNoChildJobs() {
        Job job = saveJob(createWorkflowId(createProject(workspace)), null);

        saveTaskExecution(job, null);

        List<TaskExecutionDTO> taskExecutionDTOs = getFacadeTarget().getSubflowJobTaskExecutions(getId(job));

        assertThat(taskExecutionDTOs).isEmpty();

        verify(taskExecutionService, never()).getJobTaskExecutions(anyLong());
        verify(taskExecutionService, never()).getTaskExecutions(anyList());
    }

    @Test
    void testGetSubflowJobTaskExecutionsLoadsParentTaskExecutionsInOneCall() {
        String workflowId = createWorkflowId(createProject(workspace));

        Job job = saveJob(workflowId, null);
        TaskExecution firstParentTaskExecution = saveTaskExecution(job, null);
        TaskExecution secondParentTaskExecution = saveTaskExecution(job, null);
        Job firstChildJob = saveJob(workflowId, firstParentTaskExecution.getId());
        Job secondChildJob = saveJob(workflowId, secondParentTaskExecution.getId());

        List<TaskExecutionDTO> taskExecutionDTOs = getFacadeTarget().getSubflowJobTaskExecutions(getId(job));

        assertThat(taskExecutionDTOs)
            .extracting(TaskExecutionDTO::id)
            .containsExactlyInAnyOrder(firstParentTaskExecution.getId(), secondParentTaskExecution.getId());
        assertThat(taskExecutionDTOs)
            .extracting(taskExecutionDTO -> Objects.requireNonNull(taskExecutionDTO.childJob())
                .id())
            .containsExactlyInAnyOrder(firstChildJob.getId(), secondChildJob.getId());

        verify(taskExecutionService, times(1)).getTaskExecutions(anyList());
        verify(taskExecutionService, never()).getTaskExecution(anyLong());
    }

    @Test
    void testGetSubflowJobTaskExecutionsFailsWhenParentTaskExecutionIsMissing() {
        String workflowId = createWorkflowId(createProject(workspace));

        Job job = saveJob(workflowId, null);
        TaskExecution firstParentTaskExecution = saveTaskExecution(job, null);
        TaskExecution secondParentTaskExecution = saveTaskExecution(job, null);

        saveJob(workflowId, firstParentTaskExecution.getId());
        saveJob(workflowId, secondParentTaskExecution.getId());

        doReturn(List.of(secondParentTaskExecution))
            .when(taskExecutionService)
            .getTaskExecutions(anyList());

        assertThatThrownBy(() -> getFacadeTarget().getSubflowJobTaskExecutions(getId(job)))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("'" + firstParentTaskExecution.getId() + "'");
    }

    @Test
    void testGetWorkflowExecutionLazyForChildJob() {
        Project project = createProject(workspace);

        Job rootJob = saveJob(createWorkflowId(project), null);
        TaskExecution parentTaskExecution = saveTaskExecution(rootJob, null);
        Job childJob = saveJob(createWorkflowId(project), parentTaskExecution.getId());
        TaskExecution topLevelTaskExecution = saveTaskExecution(childJob, null);
        ProjectDeployment projectDeployment = createProjectDeployment(project, "root");

        principalJobService.create(getId(rootJob), getId(projectDeployment), PlatformType.AUTOMATION);

        WorkflowExecutionDTO workflowExecutionDTO = facade.getWorkflowExecution(getId(childJob), true);

        assertThat(workflowExecutionDTO.projectDeployment())
            .extracting(ProjectDeployment::getId)
            .isEqualTo(projectDeployment.getId());
        assertThat(workflowExecutionDTO.triggerExecution()).isNull();
        assertThat(workflowExecutionDTO.focusPath())
            .containsExactly(new FocusPathElementDTO(getId(topLevelTaskExecution), null, null));
        assertThat(workflowExecutionDTO.taskExecutionCount()).isEqualTo(1L);

        JobDTO jobDTO = Objects.requireNonNull(workflowExecutionDTO.job());

        assertThat(jobDTO.taskExecutions())
            .extracting(TaskExecutionDTO::id, TaskExecutionDTO::childCount)
            .containsExactly(tuple(topLevelTaskExecution.getId(), 0));

        verify(taskExecutionService, never()).getJobTaskExecutions(anyLong());
    }

    @Test
    void testGetWorkflowExecutionWalksNestedSubflowsUpToTheRootJob() {
        Project project = createProject(workspace);

        Job rootJob = saveJob(createWorkflowId(project), null);
        TaskExecution rootTaskExecution = saveTaskExecution(rootJob, null);
        Job childJob = saveJob(createWorkflowId(project), rootTaskExecution.getId());
        TaskExecution childTaskExecution = saveTaskExecution(childJob, null);
        Job grandchildJob = saveJob(createWorkflowId(project), childTaskExecution.getId());
        ProjectDeployment projectDeployment = createProjectDeployment(project, "root");

        principalJobService.create(getId(rootJob), getId(projectDeployment), PlatformType.AUTOMATION);

        WorkflowExecutionDTO workflowExecutionDTO = facade.getWorkflowExecution(getId(grandchildJob), true);

        assertThat(workflowExecutionDTO.projectDeployment())
            .extracting(ProjectDeployment::getId)
            .isEqualTo(projectDeployment.getId());
    }

    @Test
    void testGetWorkflowExecutionOmitsTheRootDeploymentOfASubflowFromAnotherProject() {
        Project rootProject = createProject(workspace);
        Project subflowProject = createProject(workspace);

        Job rootJob = saveJob(createWorkflowId(rootProject), null);
        TaskExecution parentTaskExecution = saveTaskExecution(rootJob, null);
        Job childJob = saveJob(createWorkflowId(subflowProject), parentTaskExecution.getId());
        ProjectDeployment rootProjectDeployment = createProjectDeployment(rootProject, "root");

        principalJobService.create(getId(rootJob), getId(rootProjectDeployment), PlatformType.AUTOMATION);

        WorkflowExecutionDTO workflowExecutionDTO = facade.getWorkflowExecution(getId(childJob), true);

        assertThat(workflowExecutionDTO.project())
            .extracting(Project::getId)
            .isEqualTo(subflowProject.getId());
        assertThat(workflowExecutionDTO.projectDeployment()).isNull();
    }

    @Test
    void testGetWorkflowExecutionFailsOnACyclicSubflowJobChain() {
        String workflowId = createWorkflowId(createProject(workspace));

        Job childJob = saveJob(workflowId, null);
        Job parentJob = saveJob(workflowId, null);

        linkInCycle(childJob, parentJob);

        assertThatThrownBy(() -> facade.getWorkflowExecution(getId(childJob), true))
            .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void testGetWorkflowExecutionTaskExecutionFailsOnACyclicSubflowJobChain() {
        String workflowId = createWorkflowId(createProject(workspace));

        Job childJob = saveJob(workflowId, null);
        Job parentJob = saveJob(workflowId, null);
        Job unrelatedJob = saveJob(workflowId, null);

        linkInCycle(childJob, parentJob);

        TaskExecution taskExecution = saveTaskExecution(childJob, null);

        assertThatThrownBy(
            () -> facade.getWorkflowExecutionTaskExecution(getId(unrelatedJob), getId(taskExecution)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void testGetWorkflowExecutionLoadsSubflowWhoseParentTaskExecutionIsMissing() {
        Project project = createProject(workspace);

        Job rootJob = saveJob(createWorkflowId(project), null);
        TaskExecution parentTaskExecution = saveTaskExecution(rootJob, null);
        Job childJob = saveJob(createWorkflowId(project), parentTaskExecution.getId());
        ProjectDeployment childProjectDeployment = createProjectDeployment(project, "child");

        principalJobService.create(getId(childJob), getId(childProjectDeployment), PlatformType.AUTOMATION);

        doReturn(Optional.empty())
            .when(taskExecutionService)
            .fetchTaskExecution(getId(parentTaskExecution));

        WorkflowExecutionDTO workflowExecutionDTO = facade.getWorkflowExecution(getId(childJob), true);

        assertThat(workflowExecutionDTO.id()).isEqualTo(childJob.getId());
        assertThat(workflowExecutionDTO.projectDeployment())
            .extracting(ProjectDeployment::getId)
            .isEqualTo(childProjectDeployment.getId());
    }

    @Test
    void testGetWorkflowExecutionLoadsSubflowWhoseParentJobIsMissing() {
        Project project = createProject(workspace);

        Job rootJob = saveJob(createWorkflowId(project), null);
        TaskExecution parentTaskExecution = saveTaskExecution(rootJob, null);
        Job childJob = saveJob(createWorkflowId(project), parentTaskExecution.getId());
        ProjectDeployment childProjectDeployment = createProjectDeployment(project, "child");

        principalJobService.create(getId(childJob), getId(childProjectDeployment), PlatformType.AUTOMATION);

        doReturn(Optional.empty())
            .when(jobService)
            .fetchJob(getId(rootJob));

        WorkflowExecutionDTO workflowExecutionDTO = facade.getWorkflowExecution(getId(childJob), false);

        assertThat(workflowExecutionDTO.id()).isEqualTo(childJob.getId());
        assertThat(workflowExecutionDTO.projectDeployment())
            .extracting(ProjectDeployment::getId)
            .isEqualTo(childProjectDeployment.getId());
    }

    @Test
    void testGetWorkflowExecutionLazyResolvesEachTaskTypeDefinitionOnce() {
        Job job = saveJob(createWorkflowId(createProject(workspace)), null);

        saveTaskExecution(job, null);
        saveTaskExecution(job, null);

        WorkflowExecutionDTO workflowExecutionDTO = facade.getWorkflowExecution(getId(job), true);

        assertThat(Objects.requireNonNull(workflowExecutionDTO.job())
            .taskExecutions()).hasSize(2);

        verify(componentDefinitionService, times(1)).getComponentDefinition(anyString(), any());
    }

    @Test
    void testGetWorkflowExecutionWithoutLazyIsUnchanged() {
        Job job = saveJob(createWorkflowId(createProject(workspace)), null);
        TaskExecution parentTaskExecution = saveTaskExecution(job, null);
        TaskExecution childTaskExecution = saveTaskExecution(job, parentTaskExecution.getId());

        WorkflowExecutionDTO workflowExecutionDTO = facade.getWorkflowExecution(getId(job));

        assertThat(workflowExecutionDTO.focusPath()).isNull();
        assertThat(workflowExecutionDTO.taskExecutionCount()).isNull();

        List<TaskExecutionDTO> taskExecutionDTOs = Objects.requireNonNull(workflowExecutionDTO.job())
            .taskExecutions();

        assertThat(taskExecutionDTOs)
            .extracting(TaskExecutionDTO::id)
            .containsExactly(parentTaskExecution.getId());

        TaskExecutionDTO parentTaskExecutionDTO = taskExecutionDTOs.getFirst();

        assertThat(parentTaskExecutionDTO.childCount()).isNull();
        assertThat(parentTaskExecutionDTO.children())
            .extracting(TaskExecutionDTO::id, TaskExecutionDTO::childCount)
            .containsExactly(tuple(childTaskExecution.getId(), null));

        verify(taskExecutionService, never()).countJobTaskExecutions(anyLong(), anyList());
        verify(taskExecutionService, never()).getLatestAttemptFailedLeafJobTaskExecutions(
            anyLong(), anyList(), anyInt(), anyInt());
    }

    @Test
    void testGetWorkflowExecutionTaskExecutionChildrenRejectsForeignTask() {
        String workflowId = createWorkflowId(createProject(workspace));

        Job job = saveJob(workflowId, null);
        Job foreignJob = saveJob(workflowId, null);
        TaskExecution foreignTaskExecution = saveTaskExecution(foreignJob, null);

        assertThatThrownBy(
            () -> facade.getWorkflowExecutionTaskExecutionChildren(getId(job), getId(foreignTaskExecution), 0, 50))
                .isInstanceOf(IllegalArgumentException.class);

        verify(taskExecutionService, never()).getParentTaskExecutions(anyLong(), anyInt(), anyInt());
    }

    @Test
    void testGetWorkflowExecutionTaskExecutionChildrenReportsMissingTaskAsNotFound() {
        Job job = saveJob(createWorkflowId(createProject(workspace)), null);

        assertThatThrownBy(() -> facade.getWorkflowExecutionTaskExecutionChildren(getId(job), Long.MAX_VALUE, 0, 50))
            .isInstanceOf(NoSuchElementException.class);
        assertThatThrownBy(() -> facade.getWorkflowExecutionTaskExecution(getId(job), Long.MAX_VALUE))
            .isInstanceOf(NoSuchElementException.class);
    }

    @Nested
    class ConnectedUserProjectRunsIntTest {

        @Test
        void testGetWorkflowExecutionDeniesAConnectedUserProjectJobWithoutConnectedUserView() {
            Job job = saveConnectedUserProjectJob();

            when(permissionService.hasResourceScope(getId(job), "Job", "CONNECTED_USER_VIEW")).thenReturn(false);

            assertThatThrownBy(() -> facade.getWorkflowExecution(getId(job)))
                .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        void testGetWorkflowExecutionTaskExecutionDeniesAConnectedUserProjectJobWithoutConnectedUserView() {
            Job job = saveConnectedUserProjectJob();
            TaskExecution taskExecution = saveTaskExecutionWithData(job, null);

            when(permissionService.hasResourceScope(getId(job), "Job", "CONNECTED_USER_VIEW")).thenReturn(false);

            assertThatThrownBy(() -> facade.getWorkflowExecutionTaskExecution(getId(job), getId(taskExecution)))
                .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        void testGetWorkflowExecutionTaskExecutionAllowsAConnectedUserProjectJobWithConnectedUserView() {
            Job job = saveConnectedUserProjectJob();
            TaskExecution taskExecution = saveTaskExecutionWithData(job, null);

            TaskExecutionDTO taskExecutionDTO = facade.getWorkflowExecutionTaskExecution(
                getId(job), getId(taskExecution));

            assertThat(taskExecutionDTO.output()).isEqualTo("output-value");

            verify(permissionService).hasResourceScope(getId(job), "Job", "CONNECTED_USER_VIEW");
        }

        @Test
        void testGetWorkflowExecutionTaskExecutionSkipsConnectedUserViewForOtherJobs() {
            Job job = saveJob(createWorkflowId(createProject(workspace)), null);
            TaskExecution taskExecution = saveTaskExecutionWithData(job, null);

            facade.getWorkflowExecutionTaskExecution(getId(job), getId(taskExecution));

            verify(permissionService, never()).hasResourceScope(getId(job), "Job", "CONNECTED_USER_VIEW");
        }

        private Job saveConnectedUserProjectJob() {
            String workflowId = createWorkflowId(createProject(workspace));

            when(embeddedResourceResolver.isConnectedUserProjectWorkflow(workflowId)).thenReturn(true);

            return saveJob(workflowId, null);
        }
    }

    @Nested
    class GetWorkflowExecutionsIntTest {

        private String catalogWorkflowId;
        private Job catalogJob;
        private Project catalogProject;
        private Job otherWorkspaceJob;
        private ProjectDeployment otherWorkspaceProjectDeployment;
        private ProjectDeployment referenceProjectDeployment;
        private UUID referenceWorkflowUuid;

        @BeforeEach
        void beforeEach() {
            Workspace otherWorkspace = workspaceRepository.save(new Workspace("other-execution-workspace"));

            catalogProject = createProject(workspace);

            Project otherWorkspaceProject = createProject(otherWorkspace);

            referenceWorkflowUuid = UUID.randomUUID();
            catalogWorkflowId = createWorkflowId(catalogProject, 1, referenceWorkflowUuid);

            String otherWorkspaceWorkflowId = createWorkflowId(otherWorkspaceProject);

            referenceProjectDeployment = createProjectDeployment(catalogProject, "__EMBEDDED__ext__DEVELOPMENT");
            otherWorkspaceProjectDeployment = createProjectDeployment(
                otherWorkspaceProject, "__EMBEDDED__other__DEVELOPMENT");

            embeddedProjectDeploymentIds.add(getId(referenceProjectDeployment));
            embeddedProjectDeploymentIds.add(getId(otherWorkspaceProjectDeployment));

            catalogJob = saveJob(catalogWorkflowId, null);
            otherWorkspaceJob = saveJob(otherWorkspaceWorkflowId, null);

            principalJobService.create(
                getId(catalogJob), getId(referenceProjectDeployment), PlatformType.AUTOMATION);
            principalJobService.create(
                getId(otherWorkspaceJob), getId(otherWorkspaceProjectDeployment), PlatformType.AUTOMATION);
        }

        @Test
        void testEmbeddedIncludesWorkflowsOfEmbeddedDeploymentProjects() {
            Page<WorkflowExecutionDTO> workflowExecutionDTOPage = facade.getWorkflowExecutions(
                true, null, null, null, null, null, null, null, null, getId(workspace), 0);

            assertThat(workflowExecutionDTOPage.getContent())
                .extracting(WorkflowExecutionDTO::id)
                .containsExactly(catalogJob.getId());

            verify(projectDeploymentService, times(1)).getProjectDeployments(
                eq(true), any(), any(), any(), any());
        }

        @Test
        void testEmbeddedListingDoesNotCallTheGatedWorkspaceWorkflowFacade() {
            facade.getWorkflowExecutions(true, null, null, null, null, null, null, null, null, getId(workspace), 0);

            verify(projectFacade, never()).getWorkspaceProjectWorkflows(anyLong());
        }

        @Test
        void testEmbeddedWorkflowFilterByReferenceWorkflowUuidCoversEveryCatalogVersion() {
            String catalogWorkflowV2Id = createWorkflowId(catalogProject, 2, referenceWorkflowUuid);

            Job catalogV2Job = saveJob(catalogWorkflowV2Id, null);

            principalJobService.create(
                getId(catalogV2Job), getId(otherWorkspaceProjectDeployment), PlatformType.AUTOMATION);

            Page<WorkflowExecutionDTO> workflowExecutionDTOPage = facade.getWorkflowExecutions(
                true, null, null, null, null, null, null, referenceWorkflowUuid.toString(), null, getId(workspace),
                0);

            assertThat(workflowExecutionDTOPage.getContent())
                .extracting(WorkflowExecutionDTO::id)
                .containsExactlyInAnyOrder(catalogJob.getId(), catalogV2Job.getId());
        }

        @Test
        void testNotEmbeddedDoesNotLookUpEmbeddedDeploymentProjects() {
            Page<WorkflowExecutionDTO> workflowExecutionDTOPage = facade.getWorkflowExecutions(
                false, null, null, null, null, null, null, null, null, getId(workspace), 0);

            assertThat(workflowExecutionDTOPage.getContent()).isEmpty();

            verify(projectDeploymentService, never()).getProjectDeployments(
                eq(true), any(), any(), any(), any());
        }
    }

    @Nested
    class ProjectDeploymentOwnerIntTest {

        private Job mcpJob;
        private ProjectDeployment mcpProjectDeployment;
        private Project project;
        private Job projectJob;
        private ProjectDeployment projectProjectDeployment;

        @BeforeEach
        void beforeEach() {
            project = createProject(workspace);

            String workflowId = createWorkflowId(project);

            projectProjectDeployment = createProjectDeployment(project, "project deployment");
            mcpProjectDeployment = createProjectDeployment(project, "MCP server");

            mcpProjectDeploymentIds.add(getId(mcpProjectDeployment));

            projectJob = saveJob(workflowId, null);
            mcpJob = saveJob(workflowId, null);

            principalJobService.create(
                getId(projectJob), getId(projectProjectDeployment), PlatformType.AUTOMATION);
            principalJobService.create(getId(mcpJob), getId(mcpProjectDeployment), PlatformType.AUTOMATION);
        }

        @Test
        void testProjectSourceExcludesOwnedDeployments() {
            Page<WorkflowExecutionDTO> workflowExecutionDTOPage = facade.getWorkflowExecutions(
                false, null, WorkflowExecutionSource.PROJECT_DEPLOYMENT, null, null, null, getId(project), null, null,
                null, null,
                getId(workspace), 0);

            assertThat(workflowExecutionDTOPage.getContent())
                .extracting(WorkflowExecutionDTO::id)
                .containsExactly(projectJob.getId());
        }

        @Test
        void testAnySourceReturnsProjectAndOwnedDeployments() {
            Page<WorkflowExecutionDTO> workflowExecutionDTOPage = facade.getWorkflowExecutions(
                false, null, WorkflowExecutionSource.ANY, null, null, null, getId(project), null, null, null, null,
                getId(workspace), 0);

            assertThat(workflowExecutionDTOPage.getContent())
                .extracting(WorkflowExecutionDTO::id)
                .containsExactlyInAnyOrder(projectJob.getId(), mcpJob.getId());
        }

        @Test
        void testAnySourceMarksEachExecutionWithTheSourceOfItsDeployment() {
            Page<WorkflowExecutionDTO> workflowExecutionDTOPage = facade.getWorkflowExecutions(
                false, null, WorkflowExecutionSource.ANY, null, null, null, getId(project), null, null, null, null,
                getId(workspace), 0);

            Map<Long, WorkflowExecutionDTO> workflowExecutionDTOMap = workflowExecutionDTOPage.getContent()
                .stream()
                .collect(Collectors.toMap(WorkflowExecutionDTO::id, Function.identity()));

            assertThat(workflowExecutionDTOMap.get(projectJob.getId())
                .source()).isEqualTo(WorkflowExecutionSource.PROJECT_DEPLOYMENT);
            assertThat(workflowExecutionDTOMap.get(mcpJob.getId())
                .source()).isEqualTo(WorkflowExecutionSource.MCP_SERVER);
        }

        @Test
        void testAnySourceKeepsTheProjectDeploymentFilter() {
            Page<WorkflowExecutionDTO> workflowExecutionDTOPage = facade.getWorkflowExecutions(
                false, null, WorkflowExecutionSource.ANY, null, null, null, getId(project),
                getId(mcpProjectDeployment), null, null, null, getId(workspace), 0);

            assertThat(workflowExecutionDTOPage.getContent())
                .extracting(WorkflowExecutionDTO::id)
                .containsExactly(mcpJob.getId());
        }

        @Test
        void testOwnerReturnsOnlyItsDeployments() {
            Page<WorkflowExecutionDTO> workflowExecutionDTOPage = facade.getWorkflowExecutions(
                false, null, WorkflowExecutionSource.MCP_SERVER, null, null, null, getId(project), null, null, null,
                null, getId(workspace), 0);

            assertThat(workflowExecutionDTOPage.getContent())
                .extracting(WorkflowExecutionDTO::id)
                .containsExactly(mcpJob.getId());
        }

        @Test
        void testOwnerWithoutContributorReturnsNothing() {
            Page<WorkflowExecutionDTO> workflowExecutionDTOPage = facade.getWorkflowExecutions(
                false, null, WorkflowExecutionSource.API_COLLECTION, null, null, null, getId(project), null, null,
                null, null, getId(workspace), 0);

            assertThat(workflowExecutionDTOPage.getContent()).isEmpty();
        }

        @Test
        void testOwnerIgnoresDeploymentsOfOtherWorkspaces() {
            Workspace otherWorkspace = workspaceRepository.save(new Workspace("other-owner-workspace"));

            Page<WorkflowExecutionDTO> workflowExecutionDTOPage = facade.getWorkflowExecutions(
                false, null, WorkflowExecutionSource.MCP_SERVER, null, null, null, getId(project), null, null, null,
                null, getId(otherWorkspace), 0);

            assertThat(workflowExecutionDTOPage.getContent()).isEmpty();
        }

        @Test
        void testOwnerRejectsADeploymentItDoesNotOwn() {
            Page<WorkflowExecutionDTO> workflowExecutionDTOPage = facade.getWorkflowExecutions(
                false, null, WorkflowExecutionSource.MCP_SERVER, null, null, null, getId(project),
                getId(projectProjectDeployment), null, null, null, getId(workspace), 0);

            assertThat(workflowExecutionDTOPage.getContent()).isEmpty();
        }
    }

    @Nested
    class NarrowingScopeChecksIntTest {

        private Project project;
        private String workflowId;

        @BeforeEach
        void beforeEach() {
            project = createProject(workspace);
            workflowId = createWorkflowId(project);
        }

        @Test
        void testGetWorkflowExecutionsDeniesAWorkflowTheCallerCannotView() {
            when(permissionService.hasWorkflowScope(workflowId, "EXECUTION_VIEW")).thenReturn(false);

            assertThatThrownBy(
                () -> facade.getWorkflowExecutions(
                    false, null, null, null, null, null, null, null, workflowId, null, getId(workspace), 0))
                        .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        void testGetWorkflowExecutionsDeniesAProjectTheCallerCannotView() {
            when(permissionService.hasResourceScope(getId(project), "Project", "EXECUTION_VIEW")).thenReturn(false);

            assertThatThrownBy(
                () -> facade.getWorkflowExecutions(
                    false, null, null, null, null, getId(project), null, null, null, null, getId(workspace), 0))
                        .isInstanceOf(AccessDeniedException.class);

            verify(projectWorkflowService, never()).getProjectWorkflowIds(anyLong());
        }

        @Test
        void testGetWorkflowExecutionsDeniesAProjectDeploymentTheCallerCannotView() {
            ProjectDeployment projectDeployment = createProjectDeployment(project, "deployment");

            when(permissionService.hasResourceScope(getId(projectDeployment), "ProjectDeployment", "EXECUTION_VIEW"))
                .thenReturn(false);

            assertThatThrownBy(
                () -> facade.getWorkflowExecutions(
                    false, null, null, null, null, getId(project), getId(projectDeployment), null, null, null,
                    getId(workspace), 0))
                        .isInstanceOf(AccessDeniedException.class);
        }
    }

    /**
     * A project with two versions of one workflow (same uuid, a new workflow id per version), both declaring
     * {@code trigger_1} and {@code trigger_2}, and a deployment pointing at version 2.
     */
    @Nested
    class WorkflowExecutionRowsIntTest {

        private String previousVersionWorkflowId;
        private Project project;
        private ProjectDeployment projectDeployment;
        private String workflowId;
        private UUID workflowUuid;

        @BeforeEach
        void beforeEach() {
            project = createProject(workspace);
            workflowUuid = UUID.randomUUID();
            previousVersionWorkflowId = createWorkflowId(project, 1, workflowUuid, TRIGGER_WORKFLOW_DEFINITION);
            workflowId = createWorkflowId(project, 2, workflowUuid, TRIGGER_WORKFLOW_DEFINITION);
            projectDeployment = createProjectDeployment(project, "trigger-rows", 2);
        }

        @Test
        void testAFailedJoblessTriggerBecomesARowWithoutAJob() {
            TriggerExecution triggerExecution = saveFailedTriggerExecution(
                getId(projectDeployment), workflowUuid.toString(), "trigger_1");

            Page<WorkflowExecutionDTO> page = facade.getWorkflowExecutions(
                false, null, null, null, null, null, getId(projectDeployment), workflowId, null, getId(workspace), 0);

            assertThat(page.getTotalElements()).isEqualTo(1);

            WorkflowExecutionDTO row = page.getContent()
                .getFirst();

            assertThat(row.id()).isEqualTo(triggerExecution.getId());
            assertThat(row.isTriggerOnly()).isTrue();
            assertThat(row.job()).isNull();
            assertThat(row.workflow()).extracting(Workflow::getId)
                .isEqualTo(workflowId);
            assertThat(row.projectDeployment()).extracting(ProjectDeployment::getId)
                .isEqualTo(projectDeployment.getId());
            assertThat(row.projectVersion()).isEqualTo(2);
            assertThat(row.triggerExecution()).isNotNull()
                .extracting(TriggerExecutionDTO::status)
                .isEqualTo(TriggerExecution.Status.FAILED);
        }

        @Test
        void testTheEncodedWorkflowExecutionIdsOfEveryDeployedTriggerReachThePageQuery() {
            Project otherProject = createProject(workspace);
            UUID otherWorkflowUuid = UUID.randomUUID();

            createWorkflowId(otherProject, 1, otherWorkflowUuid, TRIGGER_WORKFLOW_DEFINITION);

            ProjectDeployment otherProjectDeployment = createProjectDeployment(otherProject, "other", 1);

            TriggerExecution firstTriggerExecution = saveFailedTriggerExecution(
                getId(projectDeployment), workflowUuid.toString(), "trigger_1");
            TriggerExecution secondTriggerExecution = saveFailedTriggerExecution(
                getId(projectDeployment), workflowUuid.toString(), "trigger_2");

            saveFailedTriggerExecution(getId(projectDeployment), workflowUuid.toString(), "undeclaredTrigger");
            saveFailedTriggerExecution(getId(otherProjectDeployment), otherWorkflowUuid.toString(), "trigger_1");

            Page<WorkflowExecutionDTO> page = facade.getWorkflowExecutions(
                false, null, null, null, null, null, getId(projectDeployment), workflowId, null, getId(workspace), 0);

            assertThat(page.getContent())
                .extracting(WorkflowExecutionDTO::id)
                .containsExactlyInAnyOrder(firstTriggerExecution.getId(), secondTriggerExecution.getId());
        }

        @Test
        void testAWorkflowFilterMatchesTheRunsOfEveryVersionOfThatWorkflow() {
            Job previousVersionJob = saveDeployedJob(previousVersionWorkflowId, Job.Status.COMPLETED);
            Job job = saveDeployedJob(workflowId, Job.Status.COMPLETED);

            saveDeployedJob(createWorkflowId(project, 2, UUID.randomUUID(), WORKFLOW_DEFINITION), Job.Status.COMPLETED);

            Page<WorkflowExecutionDTO> page = facade.getWorkflowExecutions(
                false, null, Job.Status.COMPLETED, null, null, null, getId(projectDeployment), workflowId, null,
                getId(workspace), 0);

            assertThat(page.getContent())
                .extracting(WorkflowExecutionDTO::id)
                .containsExactlyInAnyOrder(previousVersionJob.getId(), job.getId());
        }

        @Test
        void testAWorkflowFilterPinnedToAProjectVersionMatchesOnlyTheRunsOfThatVersion() {
            saveDeployedJob(previousVersionWorkflowId, Job.Status.COMPLETED);

            Job job = saveDeployedJob(workflowId, Job.Status.COMPLETED);

            Page<WorkflowExecutionDTO> page = facade.getWorkflowExecutions(
                false, null, Job.Status.COMPLETED, null, null, null, getId(projectDeployment), workflowId, 2,
                getId(workspace), 0);

            assertThat(page.getContent())
                .extracting(WorkflowExecutionDTO::id)
                .containsExactly(job.getId());
        }

        @Test
        void testAWorkflowFilterPinnedToAProjectVersionTheWorkflowIsNotInReturnsAnEmptyPage() {
            saveDeployedJob(previousVersionWorkflowId, Job.Status.COMPLETED);
            saveDeployedJob(workflowId, Job.Status.COMPLETED);
            saveFailedTriggerExecution(getId(projectDeployment), workflowUuid.toString(), "trigger_1");

            Page<WorkflowExecutionDTO> page = facade.getWorkflowExecutions(
                false, null, null, null, null, null, getId(projectDeployment), workflowId, 3, getId(workspace), 0);

            assertThat(page.getTotalElements()).isZero();
        }

        @Test
        void testAProjectVersionWithoutAWorkflowFilterLeavesTheProjectFilterMatchingEveryVersion() {
            Job previousVersionJob = saveDeployedJob(previousVersionWorkflowId, Job.Status.COMPLETED);
            Job job = saveDeployedJob(workflowId, Job.Status.COMPLETED);

            Page<WorkflowExecutionDTO> page = facade.getWorkflowExecutions(
                false, null, Job.Status.COMPLETED, null, null, getId(project), getId(projectDeployment), null, 2,
                getId(workspace), 0);

            assertThat(page.getContent())
                .extracting(WorkflowExecutionDTO::id)
                .containsExactlyInAnyOrder(previousVersionJob.getId(), job.getId());
        }

        @Test
        void testAJobRowCarriesTheProjectVersionItRanNotTheDeploymentVersion() {
            Job previousVersionJob = saveDeployedJob(previousVersionWorkflowId, Job.Status.COMPLETED);

            Page<WorkflowExecutionDTO> page = facade.getWorkflowExecutions(
                false, null, null, null, null, getId(project), getId(projectDeployment), null, null, getId(workspace),
                0);

            WorkflowExecutionDTO row = page.getContent()
                .getFirst();

            assertThat(row.id()).isEqualTo(previousVersionJob.getId());
            assertThat(row.projectVersion()).isEqualTo(1);
            assertThat(row.projectDeployment()).extracting(ProjectDeployment::getProjectVersion)
                .isEqualTo(2);
        }

        @Test
        void testTheDetailOfAJobCarriesTheProjectVersionItRanNotTheDeploymentVersion() {
            Job previousVersionJob = saveDeployedJob(previousVersionWorkflowId, Job.Status.COMPLETED);

            WorkflowExecutionDTO detail = facade.getWorkflowExecution(getId(previousVersionJob));

            assertThat(detail.id()).isEqualTo(previousVersionJob.getId());
            assertThat(detail.projectVersion()).isEqualTo(1);
        }

        @Test
        void testTheDetailOfAJobWhoseWorkflowIsNotAProjectWorkflowHasNoProjectVersion() {
            Job previousVersionJob = saveDeployedJob(previousVersionWorkflowId, Job.Status.COMPLETED);

            // project and project_workflow are both resolved from project_workflow.workflow_id, so a job's workflow
            // that has a project but no project workflow row cannot be stored; the spy drops the row
            doReturn(List.of()).when(projectWorkflowService)
                .getWorkflowProjectWorkflows(List.of(previousVersionWorkflowId));

            WorkflowExecutionDTO detail = facade.getWorkflowExecution(getId(previousVersionJob));

            assertThat(detail.projectVersion()).isNull();
        }

        @Test
        void testAWorkflowFilterOnAnIdThatIsNotAProjectWorkflowMatchesOnlyThatId() {
            Workflow standaloneWorkflow = workflowService.create(
                WORKFLOW_DEFINITION, Workflow.Format.JSON, Workflow.SourceType.JDBC);

            saveDeployedJob(Objects.requireNonNull(standaloneWorkflow.getId()), Job.Status.COMPLETED);
            saveDeployedJob(previousVersionWorkflowId, Job.Status.COMPLETED);
            saveDeployedJob(workflowId, Job.Status.COMPLETED);

            Page<WorkflowExecutionDTO> page = facade.getWorkflowExecutions(
                false, null, Job.Status.COMPLETED, null, null, null, getId(projectDeployment),
                standaloneWorkflow.getId(), null, getId(workspace), 0);

            assertThat(page.getTotalElements()).isEqualTo(1);
        }

        @Test
        void testTriggersStayOutOfThePageWhenTheStatusFilterIsNotFailed() {
            Job job = saveDeployedJob(workflowId, Job.Status.COMPLETED);
            TriggerExecution triggerExecution = saveFailedTriggerExecution(
                getId(projectDeployment), workflowUuid.toString(), "trigger_1");

            Page<WorkflowExecutionDTO> completedPage = facade.getWorkflowExecutions(
                false, null, Job.Status.COMPLETED, null, null, null, getId(projectDeployment), workflowId, null,
                getId(workspace), 0);

            assertThat(completedPage.getContent())
                .extracting(WorkflowExecutionDTO::id)
                .containsExactly(job.getId());

            Page<WorkflowExecutionDTO> unfilteredPage = facade.getWorkflowExecutions(
                false, null, null, null, null, null, getId(projectDeployment), workflowId, null, getId(workspace), 0);

            assertThat(unfilteredPage.getContent())
                .extracting(WorkflowExecutionDTO::id)
                .containsExactlyInAnyOrder(job.getId(), triggerExecution.getId());
        }

        @Test
        void testTheWorkspaceListLeavesOutTriggerExecutionsWithoutAJob() {
            Job job = saveDeployedJob(workflowId, Job.Status.COMPLETED);

            saveFailedTriggerExecution(getId(projectDeployment), workflowUuid.toString(), "trigger_1");

            Page<WorkflowExecutionDTO> page = facade.getWorkspaceWorkflowExecutions(
                getId(workspace), Environment.DEVELOPMENT.ordinal(), null, null, null, null,
                getId(projectDeployment), workflowId, 0);

            assertThat(page.getContent())
                .extracting(WorkflowExecutionDTO::id)
                .containsExactly(job.getId());
            assertThat(page.getTotalElements()).isEqualTo(1);
        }

        @Test
        void testTheDetailOfATriggerExecutionWhoseWorkflowIsGoneIsNotFound() {
            TriggerExecution triggerExecution = saveFailedTriggerExecution(
                getId(projectDeployment), UUID.randomUUID()
                    .toString(),
                "trigger_1");

            assertThatThrownBy(() -> facade.getTriggerExecutionWorkflowExecution(getId(triggerExecution)))
                .isInstanceOf(NoSuchElementException.class);
        }

        @Test
        void testTheDetailOfATriggerExecutionHasNoJobAndItsTrigger() {
            TriggerExecution triggerExecution = saveFailedTriggerExecution(
                getId(projectDeployment), workflowUuid.toString(), "trigger_1");

            WorkflowExecutionDTO detail = facade.getTriggerExecutionWorkflowExecution(getId(triggerExecution));

            assertThat(detail.id()).isEqualTo(triggerExecution.getId());
            assertThat(detail.job()).isNull();
            assertThat(detail.triggerExecution()).isNotNull()
                .extracting(TriggerExecutionDTO::title)
                .isEqualTo("Title");
            assertThat(detail.workflow()).extracting(Workflow::getId)
                .isEqualTo(workflowId);
        }

        private Job saveDeployedJob(String jobWorkflowId, Job.Status status) {
            Job job = new Job();

            job.setStatus(status);
            job.setWorkflowId(jobWorkflowId);

            job = jobRepository.save(job);

            principalJobService.create(getId(job), getId(projectDeployment), PlatformType.AUTOMATION);

            return job;
        }

        private TriggerExecution saveFailedTriggerExecution(
            long projectDeploymentId, String triggerWorkflowUuid, String triggerName) {

            WorkflowTrigger workflowTrigger = new WorkflowTrigger(
                Map.of("name", triggerName, "type", "webhook/v1/newRequest", "parameters", Map.of()));

            TriggerExecution triggerExecution = TriggerExecution.builder()
                .status(TriggerExecution.Status.FAILED)
                .startDate(Instant.now())
                .workflowExecutionId(
                    WorkflowExecutionId.of(
                        PlatformType.AUTOMATION, projectDeploymentId, triggerWorkflowUuid, triggerName))
                .workflowTrigger(workflowTrigger)
                .build();

            return triggerExecutionService.create(triggerExecution);
        }
    }

    @Nested
    class WorkspaceScopedIntTest {

        private Job job;
        private Job otherEnvironmentJob;
        private Job otherWorkspaceJob;
        private Project otherWorkspaceProject;
        private ProjectDeployment otherWorkspaceProjectDeployment;
        private String otherWorkspaceWorkflowId;
        private Project project;
        private ProjectDeployment productionProjectDeployment;
        private ProjectDeployment projectDeployment;
        private String workflowId;

        @BeforeEach
        void beforeEach() {
            project = createProject(workspace);
            workflowId = createWorkflowId(project);
            projectDeployment = createProjectDeployment(project, "development");
            productionProjectDeployment = createProjectDeployment(project, "production", Environment.PRODUCTION);

            Workspace otherWorkspace = workspaceRepository.save(new Workspace("other-execution-workspace"));

            otherWorkspaceProject = createProject(otherWorkspace);
            otherWorkspaceWorkflowId = createWorkflowId(otherWorkspaceProject);
            otherWorkspaceProjectDeployment = createProjectDeployment(otherWorkspaceProject, "other-workspace");

            job = saveDeployedJob(workflowId, projectDeployment);
            otherEnvironmentJob = saveDeployedJob(workflowId, productionProjectDeployment);
            otherWorkspaceJob = saveDeployedJob(otherWorkspaceWorkflowId, otherWorkspaceProjectDeployment);

            ProjectWorkflowDTO projectWorkflowDTO = mock(ProjectWorkflowDTO.class);

            when(projectWorkflowDTO.getId()).thenReturn(workflowId);
            when(projectFacade.getWorkspaceProjectWorkflows(getId(workspace))).thenReturn(List.of(projectWorkflowDTO));
        }

        @Test
        void testGetWorkspaceWorkflowExecutionReturnsAnExecutionOfTheWorkspaceAndEnvironment() {
            WorkflowExecutionDTO workflowExecutionDTO = facade.getWorkspaceWorkflowExecution(
                getId(workspace), Environment.DEVELOPMENT.ordinal(), getId(job));

            assertThat(workflowExecutionDTO.id()).isEqualTo(job.getId());
        }

        @Test
        void testGetWorkspaceWorkflowExecutionHidesAsNotFoundAnExecutionOfAnotherWorkspace() {
            assertThatThrownBy(
                () -> facade.getWorkspaceWorkflowExecution(
                    getId(workspace), Environment.DEVELOPMENT.ordinal(), getId(otherWorkspaceJob)))
                        .isInstanceOf(NotFoundException.class);
        }

        @Test
        void testGetWorkspaceWorkflowExecutionHidesAsNotFoundAnExecutionOfAnotherEnvironment() {
            assertThatThrownBy(
                () -> facade.getWorkspaceWorkflowExecution(
                    getId(workspace), Environment.DEVELOPMENT.ordinal(), getId(otherEnvironmentJob)))
                        .isInstanceOf(NotFoundException.class);
        }

        @Test
        void testGetWorkspaceWorkflowExecutionHidesAsNotFoundAnExecutionOfAnOwnedDeployment() {
            ProjectDeployment mcpProjectDeployment = createProjectDeployment(project, "mcp-server");

            mcpProjectDeploymentIds.add(getId(mcpProjectDeployment));

            Job mcpJob = saveDeployedJob(workflowId, mcpProjectDeployment);

            assertThatThrownBy(
                () -> facade.getWorkspaceWorkflowExecution(
                    getId(workspace), Environment.DEVELOPMENT.ordinal(), getId(mcpJob)))
                        .isInstanceOf(NotFoundException.class);
        }

        @Test
        void testGetWorkspaceWorkflowExecutionsHidesAsNotFoundAnOwnedDeployment() {
            ProjectDeployment embeddedProjectDeployment = createProjectDeployment(project, "connected-user");

            embeddedProjectDeploymentIds.add(getId(embeddedProjectDeployment));

            assertThatThrownBy(
                () -> facade.getWorkspaceWorkflowExecutions(
                    getId(workspace), Environment.DEVELOPMENT.ordinal(), null, null, null, null,
                    getId(embeddedProjectDeployment), null, 0))
                        .isInstanceOf(NotFoundException.class);
        }

        @Test
        void testGetWorkspaceWorkflowExecutionHidesAsNotFoundAnExecutionOfAnOwnedProject() {
            embeddedAutomationProjectIds.add(getId(project));

            assertThatThrownBy(
                () -> facade.getWorkspaceWorkflowExecution(
                    getId(workspace), Environment.DEVELOPMENT.ordinal(), getId(job)))
                        .isInstanceOf(NotFoundException.class);
        }

        @Test
        void testGetWorkspaceWorkflowExecutionsHidesAsNotFoundADeploymentOfAnOwnedProject() {
            embeddedAutomationProjectIds.add(getId(project));

            assertThatThrownBy(
                () -> facade.getWorkspaceWorkflowExecutions(
                    getId(workspace), Environment.DEVELOPMENT.ordinal(), null, null, null, null,
                    getId(projectDeployment), null, 0))
                        .isInstanceOf(NotFoundException.class);
        }

        @Test
        void testGetWorkspaceWorkflowExecutionsHidesAsNotFoundAnOwnedProject() {
            embeddedAutomationProjectIds.add(getId(project));

            assertThatThrownBy(
                () -> facade.getWorkspaceWorkflowExecutions(
                    getId(workspace), Environment.DEVELOPMENT.ordinal(), null, null, null, getId(project), null,
                    null, 0))
                        .isInstanceOf(NotFoundException.class);
        }

        @Test
        void testGetWorkspaceWorkflowExecutionHidesAsNotFoundAnExecutionWithoutADeployment() {
            Job testRunJob = saveJob(workflowId, null);

            assertThatThrownBy(
                () -> facade.getWorkspaceWorkflowExecution(
                    getId(workspace), Environment.DEVELOPMENT.ordinal(), getId(testRunJob)))
                        .isInstanceOf(NotFoundException.class);
        }

        @Test
        void testGetWorkspaceWorkflowExecutionHidesAsNotFoundAnUnknownExecution() {
            assertThatThrownBy(
                () -> facade.getWorkspaceWorkflowExecution(
                    getId(workspace), Environment.DEVELOPMENT.ordinal(), Long.MAX_VALUE))
                        .isInstanceOf(NotFoundException.class);
        }

        @Test
        void testGetWorkspaceWorkflowExecutionsListsOnlyExecutionsOfTheWorkspaceAndEnvironment() {
            Page<WorkflowExecutionDTO> page = facade.getWorkspaceWorkflowExecutions(
                getId(workspace), Environment.DEVELOPMENT.ordinal(), null, null, null, null, null, null, 0);

            assertThat(page.getContent())
                .extracting(WorkflowExecutionDTO::id)
                .containsExactly(job.getId());
        }

        @Test
        void testGetWorkspaceWorkflowExecutionsFilteredByAProjectOfTheWorkspace() {
            Page<WorkflowExecutionDTO> page = facade.getWorkspaceWorkflowExecutions(
                getId(workspace), Environment.DEVELOPMENT.ordinal(), null, null, null, getId(project), null, null,
                0);

            assertThat(page.getContent())
                .extracting(WorkflowExecutionDTO::id)
                .containsExactly(job.getId());
        }

        @Test
        void testGetWorkspaceWorkflowExecutionsHidesAsNotFoundAProjectOfAnotherWorkspace() {
            assertThatThrownBy(
                () -> facade.getWorkspaceWorkflowExecutions(
                    getId(workspace), Environment.DEVELOPMENT.ordinal(), null, null, null,
                    getId(otherWorkspaceProject), null, null, 0))
                        .isInstanceOf(NotFoundException.class);
        }

        @Test
        void testGetWorkspaceWorkflowExecutionsHidesAsNotFoundADeploymentOfAnotherWorkspace() {
            assertThatThrownBy(
                () -> facade.getWorkspaceWorkflowExecutions(
                    getId(workspace), Environment.DEVELOPMENT.ordinal(), null, null, null, null,
                    getId(otherWorkspaceProjectDeployment), null, 0))
                        .isInstanceOf(NotFoundException.class);
        }

        @Test
        void testGetWorkspaceWorkflowExecutionsHidesAsNotFoundADeploymentOfAnotherEnvironment() {
            assertThatThrownBy(
                () -> facade.getWorkspaceWorkflowExecutions(
                    getId(workspace), Environment.DEVELOPMENT.ordinal(), null, null, null, null,
                    getId(productionProjectDeployment), null, 0))
                        .isInstanceOf(NotFoundException.class);
        }

        @Test
        void testGetWorkspaceWorkflowExecutionsHidesAsNotFoundAWorkflowOfAnotherWorkspace() {
            assertThatThrownBy(
                () -> facade.getWorkspaceWorkflowExecutions(
                    getId(workspace), Environment.DEVELOPMENT.ordinal(), null, null, null, null, null,
                    otherWorkspaceWorkflowId, 0))
                        .isInstanceOf(NotFoundException.class);
        }

        private Job saveDeployedJob(String jobWorkflowId, ProjectDeployment jobProjectDeployment) {
            Job deployedJob = new Job();

            deployedJob.setStatus(Job.Status.COMPLETED);
            deployedJob.setWorkflowId(jobWorkflowId);

            deployedJob = jobRepository.save(deployedJob);

            principalJobService.create(getId(deployedJob), getId(jobProjectDeployment), PlatformType.AUTOMATION);

            return deployedJob;
        }
    }

    private Project createProject(Workspace projectWorkspace) {
        Project project = Project.builder()
            .name("project-" + UUID.randomUUID())
            .workspaceId(projectWorkspace.getId())
            .build();

        return projectService.create(project);
    }

    private ProjectDeployment createProjectDeployment(Project project, String name) {
        return createProjectDeployment(project, name, 1);
    }

    private ProjectDeployment createProjectDeployment(Project project, String name, Environment environment) {
        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setEnvironment(environment);
        projectDeployment.setName(name);
        projectDeployment.setProjectId(project.getId());
        projectDeployment.setProjectVersion(1);

        return projectDeploymentService.create(projectDeployment);
    }

    private ProjectDeployment createProjectDeployment(Project project, String name, int projectVersion) {
        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setEnvironment(Environment.DEVELOPMENT);
        projectDeployment.setName(name);
        projectDeployment.setProjectId(project.getId());
        projectDeployment.setProjectVersion(projectVersion);

        return projectDeploymentService.create(projectDeployment);
    }

    private String createWorkflowId(Project project) {
        return createWorkflowId(project, 1, UUID.randomUUID());
    }

    private String createWorkflowId(Project project, int projectVersion, UUID workflowUuid) {
        return createWorkflowId(project, projectVersion, workflowUuid, WORKFLOW_DEFINITION);
    }

    private String createWorkflowId(Project project, int projectVersion, UUID workflowUuid, String definition) {
        Workflow workflow = workflowService.create(definition, Workflow.Format.JSON, Workflow.SourceType.JDBC);

        String workflowId = Objects.requireNonNull(workflow.getId());

        projectWorkflowRepository.save(
            new ProjectWorkflow(getId(project), projectVersion, workflowId, workflowUuid));

        return workflowId;
    }

    private ProjectWorkflowExecutionFacadeImpl getFacadeTarget() {
        return AopTestUtils.getTargetObject(facade);
    }

    private static long getId(Job job) {
        return Objects.requireNonNull(job.getId());
    }

    private static long getId(Project project) {
        return Objects.requireNonNull(project.getId());
    }

    private static long getId(ProjectDeployment projectDeployment) {
        return Objects.requireNonNull(projectDeployment.getId());
    }

    private static long getId(TaskExecution taskExecution) {
        return Objects.requireNonNull(taskExecution.getId());
    }

    private static long getId(TriggerExecution triggerExecution) {
        return Objects.requireNonNull(triggerExecution.getId());
    }

    private static long getId(Workspace workspace) {
        return Objects.requireNonNull(workspace.getId());
    }

    private void linkInCycle(Job childJob, Job parentJob) {
        TaskExecution childTaskExecution = saveTaskExecution(childJob, null);
        TaskExecution parentTaskExecution = saveTaskExecution(parentJob, null);

        childJob.setParentTaskExecutionId(parentTaskExecution.getId());
        parentJob.setParentTaskExecutionId(childTaskExecution.getId());

        jobRepository.save(childJob);
        jobRepository.save(parentJob);
    }

    private Job saveJob(String workflowId, Long parentTaskExecutionId) {
        Job job = new Job();

        job.setParentTaskExecutionId(parentTaskExecutionId);
        job.setStatus(Job.Status.STARTED);
        job.setWorkflowId(workflowId);

        return jobRepository.save(job);
    }

    private TaskExecution saveTaskExecution(Job job, Long parentId) {
        TaskExecution taskExecution = TaskExecution.builder()
            .jobId(job.getId())
            .parentId(parentId)
            .status(TaskExecution.Status.COMPLETED)
            .workflowTask(
                new WorkflowTask(
                    Map.of("name", "task", "type", "myComponent/v1/myAction", "parameters", Map.of("evaluated", true))))
            .build();

        return taskExecutionRepository.save(taskExecution);
    }

    private TaskExecution saveTaskExecutionWithData(Job job, Long parentId) {
        return saveTaskExecutionWithData(saveTaskExecution(job, parentId), job, Map.of("context", true));
    }

    private TaskExecution saveTaskExecutionWithData(Job job, Map<String, ?> parameters, Map<String, ?> context) {
        TaskExecution taskExecution = TaskExecution.builder()
            .jobId(job.getId())
            .status(TaskExecution.Status.COMPLETED)
            .workflowTask(
                new WorkflowTask(Map.of("name", "task", "type", "myComponent/v1/myAction", "parameters", parameters)))
            .build();

        return saveTaskExecutionWithData(taskExecutionRepository.save(taskExecution), job, context);
    }

    private TaskExecution saveTaskExecutionWithData(TaskExecution taskExecution, Job job, Map<String, ?> context) {
        long taskExecutionId = getId(taskExecution);

        contextService.push(
            taskExecutionId, Context.Classname.TASK_EXECUTION,
            taskFileStorage.storeContextValue(taskExecutionId, Context.Classname.TASK_EXECUTION, context));

        taskExecution.setOutput(taskFileStorage.storeTaskExecutionOutput(getId(job), taskExecutionId, "output-value"));

        return taskExecutionRepository.save(taskExecution);
    }

    static class OwnedIds {

        private final Set<Long> ids = ConcurrentHashMap.newKeySet();

        void add(long id) {
            ids.add(id);
        }

        void clear() {
            ids.clear();
        }

        String getConditionTemplate() {
            if (ids.isEmpty()) {
                return "%1$s = 0";
            }

            return "%1$s IN (" + ids.stream()
                .map(String::valueOf)
                .collect(Collectors.joining(", ")) + ")";
        }
    }

    @Configuration
    @EnableAutoConfiguration
    @Import({
        CacheConfiguration.class, ContextServiceImpl.class, EnvironmentServiceImpl.class, JacksonConfiguration.class,
        LiquibaseConfiguration.class, PostgreSQLContainerConfiguration.class,
        PrincipalJobServiceImpl.class, ProjectCallback.class, ProjectDeploymentServiceImpl.class,
        ProjectServiceImpl.class,
        ProjectWorkflowCallback.class,
        ProjectWorkflowExecutionFacadeImpl.class, ProjectWorkflowServiceImpl.class,
        TaskExecutionServiceImpl.class, TriggerExecutionServiceImpl.class, WorkflowExecutionRowRepositoryImpl.class,
        WorkflowExecutionRowServiceImpl.class, WorkflowServiceImpl.class
    })
    static class ProjectWorkflowExecutionFacadeIntTestConfiguration {

        @Bean
        OwnedIds embeddedProjectDeploymentIds() {
            return new OwnedIds();
        }

        @Bean
        ProjectDeploymentOwnerContributor embeddedProjectDeploymentOwnerContributor(
            OwnedIds embeddedProjectDeploymentIds) {

            return ProjectDeploymentOwnerContributor.of(
                ProjectDeploymentOwner.EMBEDDED, embeddedProjectDeploymentIds::getConditionTemplate);
        }

        @Bean
        OwnedIds embeddedAutomationProjectIds() {
            return new OwnedIds();
        }

        @Bean
        ProjectOwnerContributor embeddedAutomationProjectOwnerContributor(OwnedIds embeddedAutomationProjectIds) {
            return ProjectOwnerContributor.of(
                ProjectOwner.EMBEDDED_AUTOMATION_PROJECT, embeddedAutomationProjectIds::getConditionTemplate);
        }

        @Bean
        OwnedIds mcpProjectDeploymentIds() {
            return new OwnedIds();
        }

        @Bean
        ProjectDeploymentOwnerContributor mcpProjectDeploymentOwnerContributor(
            OwnedIds mcpProjectDeploymentIds) {

            return ProjectDeploymentOwnerContributor.of(
                ProjectDeploymentOwner.MCP_SERVER, mcpProjectDeploymentIds::getConditionTemplate);
        }

        @Bean
        Evaluator evaluator() {
            return SpelEvaluator.create();
        }

        @Bean
        JobService jobService(JobRepository jobRepository) {
            return new JobServiceImpl(jobRepository);
        }

        @Bean
        ResourceVisibilityPolicyRegistry resourceVisibilityPolicyRegistry() {
            return new ResourceVisibilityPolicyRegistry(List.of(new ProjectVisibilityPolicy()));
        }

        @Bean
        TaskFileStorage taskFileStorage() {
            return new TaskFileStorageImpl(new Base64FileStorageService());
        }

        @Configuration
        @EnableJdbcAuditing(auditorAwareRef = "auditorProvider", dateTimeProviderRef = "auditingDateTimeProvider")
        static class ProjectWorkflowExecutionFacadeIntTestJdbcConfiguration extends AbstractIntTestJdbcConfiguration {

            private final ObjectMapper objectMapper;

            @SuppressFBWarnings("EI2")
            ProjectWorkflowExecutionFacadeIntTestJdbcConfiguration(ObjectMapper objectMapper) {
                this.objectMapper = objectMapper;
            }

            @Override
            protected List<?> userConverters() {
                return List.of(
                    new ExecutionErrorToStringConverter(objectMapper), new FileEntryToStringConverter(objectMapper),
                    new JobResumeIdToStringConverter(), new MapWrapperToStringConverter(objectMapper),
                    new StringToExecutionErrorConverter(objectMapper), new StringToFileEntryConverter(objectMapper),
                    new StringToJobResumeIdConverter(), new StringToMapWrapperConverter(objectMapper),
                    new StringToTypedValueConverter(objectMapper),
                    new StringToWebhooksConverter(objectMapper),
                    new StringToWorkflowExecutionIdConverter(), new StringToWorkflowTaskConverter(objectMapper),
                    new StringToWorkflowTriggerConverter(objectMapper),
                    new TypedValueToStringConverter(objectMapper),
                    new WebhooksToStringConverter(objectMapper),
                    new WorkflowExecutionIdToStringConverter(), new WorkflowTaskToStringConverter(objectMapper),
                    new WorkflowTriggerToStringConverter(objectMapper));
            }
        }
    }
}
