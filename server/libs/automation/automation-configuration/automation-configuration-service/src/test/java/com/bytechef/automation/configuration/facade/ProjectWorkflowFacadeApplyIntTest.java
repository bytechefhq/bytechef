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
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.repository.WorkflowCrudRepository;
import com.bytechef.automation.configuration.config.ProjectIntTestConfiguration;
import com.bytechef.automation.configuration.config.ProjectIntTestConfigurationSharedMocks;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.dto.ProjectWorkflowDTO;
import com.bytechef.automation.configuration.dto.WorkflowApplyResultDTO;
import com.bytechef.automation.configuration.exception.WorkflowApplyException;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.ProjectWorkflowRepository;
import com.bytechef.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.automation.configuration.service.PreBuiltTemplateService;
import com.bytechef.automation.configuration.service.SharedTemplateService;
import com.bytechef.automation.configuration.util.ProjectDeploymentFacadeHelper;
import com.bytechef.automation.configuration.workflow.CallableWorkflowCheck;
import com.bytechef.automation.configuration.workflow.ScheduledWorkflowChecker;
import com.bytechef.automation.configuration.workflow.WorkflowKind;
import com.bytechef.platform.category.repository.CategoryRepository;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.file.storage.SharedTemplateFileStorage;
import com.bytechef.platform.tag.repository.TagRepository;
import com.bytechef.platform.workflow.validator.WorkflowValidatorFacade;
import com.bytechef.platform.workflow.validator.WorkflowValidatorFacade.WorkflowValidationResult;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = ProjectIntTestConfiguration.class,
    properties = {
        "bytechef.workflow.repository.jdbc.enabled=true"
    })
@Import(PostgreSQLContainerConfiguration.class)
@ProjectIntTestConfigurationSharedMocks
class ProjectWorkflowFacadeApplyIntTest {

    private static final long DEVELOPMENT_ENVIRONMENT_ID = 0;
    private static final String EMPTY_DEFINITION = "{\"label\":\"Apply Workflow\",\"tasks\":[]}";
    private static final String INCOMPLETE_DEFINITION =
        "{\"label\":\"Apply Workflow\",\"tasks\":[{\"name\":\"slack_1\",\"type\":\"slack/v1/sendMessage\"," +
            "\"parameters\":{}}]}";
    private static final String MISSING_PROPERTY_ERROR = "slack_1: property 'text' is required";
    private static final String SLACK_DEFINITION =
        "{\"label\":\"Apply Workflow\",\"tasks\":[{\"name\":\"slack_1\",\"type\":\"slack/v1/sendMessage\"," +
            "\"parameters\":{\"text\":\"hi\"}}]}";

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ComponentDefinitionService componentDefinitionService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ProjectDeploymentFacadeHelper projectDeploymentFacadeHelper;

    @Autowired
    private ProjectFacade projectFacade;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private ProjectWorkflowFacade projectWorkflowFacade;

    @Autowired
    private ProjectWorkflowRepository projectWorkflowRepository;

    @MockitoBean
    private PreBuiltTemplateService preBuiltTemplateService;

    @MockitoBean
    private ScheduledWorkflowChecker scheduledWorkflowChecker;

    @MockitoBean
    private SharedTemplateFileStorage sharedTemplateFileStorage;

    @MockitoBean
    private SharedTemplateService sharedTemplateService;

    @Autowired
    private TagRepository tagRepository;

    @MockitoBean
    private WorkflowValidatorFacade workflowValidatorFacade;

    @Autowired
    private WorkflowCrudRepository workflowRepository;

    @Autowired
    private WorkflowTestConfigurationService workflowTestConfigurationService;

    private Workspace workspace;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    @AfterEach
    void afterEach() {
        projectWorkflowRepository.deleteAll();
        projectRepository.deleteAll();

        for (Workflow workflow : workflowRepository.findAll()) {
            workflowTestConfigurationService.delete(workflow.getId());

            workflowRepository.deleteById(workflow.getId());
        }

        workspaceRepository.deleteAll();

        categoryRepository.deleteAll();
        tagRepository.deleteAll();
    }

    @BeforeEach
    void beforeEach() {
        workspace = workspaceRepository.save(new Workspace("test"));

        when(workflowValidatorFacade.validateWorkflow(anyString(), any(), anyLong()))
            .thenReturn(new WorkflowValidationResult(List.of(), List.of()));
        when(workflowValidatorFacade.validateWorkflow(eq(INCOMPLETE_DEFINITION), any(), anyLong()))
            .thenReturn(new WorkflowValidationResult(List.of(MISSING_PROPERTY_ERROR), List.of()));
        when(scheduledWorkflowChecker.kind()).thenReturn(WorkflowKind.SCHEDULED);
    }

    @Test
    void testApplyWorkflowSavesAndReturnsNewVersion() {
        String workflowId = addWorkflow(createProject());

        int version = getStoredVersion(workflowId);

        WorkflowApplyResultDTO workflowApplyResultDTO = projectWorkflowFacade.applyWorkflow(
            workflowId, "{\"label\":\"Applied\",\"tasks\":[]}", version, null, DEVELOPMENT_ENVIRONMENT_ID, null);

        ProjectWorkflowDTO projectWorkflowDTO = workflowApplyResultDTO.projectWorkflow();

        assertThat(projectWorkflowDTO.getVersion()).isEqualTo(version + 1);
        assertThat(projectWorkflowDTO.getLabel()).isEqualTo("Applied");
        assertThat(workflowApplyResultDTO.warnings()).isEmpty();
    }

    @Test
    void testApplyWorkflowRefusesDisallowedComponent() {
        String workflowId = addWorkflow(createProject());

        int version = getStoredVersion(workflowId);

        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

        when(componentDefinition.isConnectionRequired()).thenReturn(true);
        when(componentDefinitionService.fetchComponentDefinition(eq("slack"), isNull()))
            .thenReturn(Optional.of(componentDefinition));

        WorkflowApplyException workflowApplyException = catchApplyException(
            workflowId, SLACK_DEFINITION, version, null, Set.of("httpClient"));

        assertThat(workflowApplyException.reason()).isEqualTo(WorkflowApplyException.Reason.DISALLOWED_COMPONENTS);
        assertThat(workflowApplyException.problems()).containsExactly("slack");
        assertThat(getStoredVersion(workflowId)).isEqualTo(version);
    }

    @Test
    void testApplyWorkflowAcceptsAllowedComponent() {
        String workflowId = addWorkflow(createProject());

        int version = getStoredVersion(workflowId);

        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

        when(componentDefinition.isConnectionRequired()).thenReturn(true);
        when(componentDefinitionService.fetchComponentDefinition(eq("slack"), isNull()))
            .thenReturn(Optional.of(componentDefinition));

        WorkflowApplyResultDTO workflowApplyResultDTO = projectWorkflowFacade.applyWorkflow(
            workflowId, SLACK_DEFINITION, version, null, DEVELOPMENT_ENVIRONMENT_ID, Set.of("slack"));

        ProjectWorkflowDTO projectWorkflowDTO = workflowApplyResultDTO.projectWorkflow();

        assertThat(projectWorkflowDTO.getVersion()).isEqualTo(version + 1);

        Workflow storedWorkflow = workflowRepository.findById(workflowId)
            .orElseThrow();

        assertThat(storedWorkflow.getDefinition()).isEqualTo(SLACK_DEFINITION);
    }

    @Test
    void testApplyWorkflowRefusesPublishedWorkflowAndNamesDraft() {
        ProjectDTO projectDTO = createProject();

        String workflowId = addWorkflow(projectDTO);

        int version = getStoredVersion(workflowId);

        projectFacade.publishProject(projectDTO.id(), "first", false);

        ProjectWorkflow publishedProjectWorkflow = projectWorkflowRepository.findByWorkflowId(workflowId)
            .orElseThrow();

        ProjectWorkflow draftProjectWorkflow = projectWorkflowRepository
            .findByProjectIdAndProjectVersionAndUuid(projectDTO.id(), 2, publishedProjectWorkflow.getUuid())
            .orElseThrow();

        WorkflowApplyException workflowApplyException = catchApplyException(
            workflowId, EMPTY_DEFINITION, version, null, null);

        assertThat(workflowApplyException.reason()).isEqualTo(WorkflowApplyException.Reason.NOT_DRAFT);
        assertThat(workflowApplyException.getMessage()).contains(draftProjectWorkflow.getWorkflowId());
        assertThat(getStoredVersion(workflowId)).isEqualTo(version);
    }

    @Test
    void testApplyWorkflowRefusesStaleVersion() {
        String workflowId = addWorkflow(createProject());

        int version = getStoredVersion(workflowId);

        projectWorkflowFacade.updateWorkflow(workflowId, "{\"label\":\"Edited\",\"tasks\":[]}", version);

        WorkflowApplyException workflowApplyException = catchApplyException(
            workflowId, EMPTY_DEFINITION, version, null, null);

        assertThat(workflowApplyException.reason()).isEqualTo(WorkflowApplyException.Reason.VERSION_CONFLICT);
        assertThat(getStoredVersion(workflowId)).isEqualTo(version + 1);
    }

    @Test
    void testApplyWorkflowSecondApplyOfSameVersionIsRefused() {
        String workflowId = addWorkflow(createProject());

        int version = getStoredVersion(workflowId);

        String firstDefinition = "{\"label\":\"First\",\"tasks\":[]}";

        projectWorkflowFacade.applyWorkflow(workflowId, firstDefinition, version, null, DEVELOPMENT_ENVIRONMENT_ID,
            null);

        WorkflowApplyException workflowApplyException = catchApplyException(
            workflowId, "{\"label\":\"Second\",\"tasks\":[]}", version, null, null);

        assertThat(workflowApplyException.reason()).isEqualTo(WorkflowApplyException.Reason.VERSION_CONFLICT);

        Workflow storedWorkflow = workflowRepository.findById(workflowId)
            .orElseThrow();

        assertThat(storedWorkflow.getDefinition()).isEqualTo(firstDefinition);
    }

    @Test
    void testApplyWorkflowConcurrentSaveIsVersionConflict() {
        String workflowId = addWorkflow(createProject());

        int version = getStoredVersion(workflowId);

        jdbcTemplate.update("UPDATE workflow SET version = version + 1 WHERE id = ?", workflowId);

        WorkflowApplyException workflowApplyException = catchApplyException(
            workflowId, "{\"label\":\"Concurrent\",\"tasks\":[]}", version, null, null);

        assertThat(workflowApplyException.reason()).isEqualTo(WorkflowApplyException.Reason.VERSION_CONFLICT);
        assertThat(workflowApplyException.getMessage())
            .startsWith(
                "Workflow %s was modified after version %d was read (current version %d)".formatted(
                    workflowId, version, version + 1));

        Workflow storedWorkflow = workflowRepository.findById(workflowId)
            .orElseThrow();

        assertThat(storedWorkflow.getVersion()).isEqualTo(version + 1);
        assertThat(storedWorkflow.getDefinition()).isEqualTo(EMPTY_DEFINITION);
    }

    @Test
    void testApplyWorkflowBlocksOnValidationErrors() {
        String workflowId = addWorkflow(createProject());

        int version = getStoredVersion(workflowId);

        WorkflowApplyException workflowApplyException = catchApplyException(
            workflowId, INCOMPLETE_DEFINITION, version, null, null);

        assertThat(workflowApplyException.reason()).isEqualTo(WorkflowApplyException.Reason.VALIDATION);
        assertThat(workflowApplyException.problems()).containsExactly(MISSING_PROPERTY_ERROR);

        Workflow storedWorkflow = workflowRepository.findById(workflowId)
            .orElseThrow();

        assertThat(storedWorkflow.getVersion()).isEqualTo(version);
        assertThat(storedWorkflow.getDefinition()).isEqualTo(EMPTY_DEFINITION);
    }

    @Test
    void testApplyWorkflowKindFailureRollsBack() {
        ProjectDTO projectDTO = createProject();

        String workflowId = addWorkflow(projectDTO);

        int version = getStoredVersion(workflowId);
        Instant projectLastModifiedDate = getProjectLastModifiedDate(projectDTO.id());

        when(scheduledWorkflowChecker.check(workflowId))
            .thenReturn(new CallableWorkflowCheck(List.of("trigger is none, not a schedule trigger"), null));

        WorkflowApplyException workflowApplyException = catchApplyException(
            workflowId, "{\"label\":\"Renamed\",\"tasks\":[]}", version, WorkflowKind.SCHEDULED, null);

        assertThat(workflowApplyException.reason()).isEqualTo(WorkflowApplyException.Reason.KIND);
        assertThat(workflowApplyException.problems()).containsExactly("trigger is none, not a schedule trigger");

        Workflow storedWorkflow = workflowRepository.findById(workflowId)
            .orElseThrow();

        assertThat(storedWorkflow.getVersion()).isEqualTo(version);
        assertThat(storedWorkflow.getDefinition()).isEqualTo(EMPTY_DEFINITION);
        assertThat(getStoredVersion(workflowId)).isEqualTo(version);
        assertThat(getProjectLastModifiedDate(projectDTO.id())).isEqualTo(projectLastModifiedDate);
    }

    @Test
    void testApplyWorkflowUnknownKindIsRefused() {
        String workflowId = addWorkflow(createProject());

        int version = getStoredVersion(workflowId);

        WorkflowApplyException workflowApplyException = catchApplyException(
            workflowId, EMPTY_DEFINITION, version, WorkflowKind.APP_CALLABLE, null);

        assertThat(workflowApplyException.reason()).isEqualTo(WorkflowApplyException.Reason.KIND);
        assertThat(workflowApplyException.getMessage())
            .isEqualTo("Workflow kind APP_CALLABLE is not available on this server");
        assertThat(getStoredVersion(workflowId)).isEqualTo(version);
    }

    @Test
    void testEditorUpdateStillAcceptsIncompleteWorkflow() {
        String workflowId = addWorkflow(createProject());

        int version = getStoredVersion(workflowId);

        ProjectWorkflowDTO projectWorkflowDTO = projectWorkflowFacade.updateWorkflow(
            workflowId, INCOMPLETE_DEFINITION, version);

        assertThat(projectWorkflowDTO.getVersion()).isEqualTo(version + 1);

        Workflow storedWorkflow = workflowRepository.findById(workflowId)
            .orElseThrow();

        assertThat(storedWorkflow.getDefinition()).isEqualTo(INCOMPLETE_DEFINITION);
    }

    private String addWorkflow(ProjectDTO projectDTO) {
        ProjectWorkflow projectWorkflow = projectWorkflowFacade.addWorkflow(projectDTO.id(), EMPTY_DEFINITION);

        return projectWorkflow.getWorkflowId();
    }

    private WorkflowApplyException catchApplyException(
        String workflowId, String definition, int version, @Nullable WorkflowKind workflowKind,
        @Nullable Set<String> allowedComponentNames) {

        Throwable throwable = catchThrowable(
            () -> projectWorkflowFacade.applyWorkflow(
                workflowId, definition, version, workflowKind, DEVELOPMENT_ENVIRONMENT_ID, allowedComponentNames));

        assertThat(throwable).isInstanceOf(WorkflowApplyException.class);

        return (WorkflowApplyException) throwable;
    }

    private ProjectDTO createProject() {
        return projectDeploymentFacadeHelper.createProject(workspace.getId());
    }

    private Instant getProjectLastModifiedDate(long projectId) {
        Project project = projectRepository.findById(projectId)
            .orElseThrow();

        return project.getLastModifiedDate();
    }

    private int getStoredVersion(String workflowId) {
        ProjectWorkflowDTO projectWorkflowDTO = projectWorkflowFacade.getProjectWorkflow(workflowId);

        return projectWorkflowDTO.getVersion();
    }
}
