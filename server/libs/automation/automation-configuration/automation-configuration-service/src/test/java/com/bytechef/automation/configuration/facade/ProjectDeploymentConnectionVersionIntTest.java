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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.automation.configuration.config.ProjectIntTestConfiguration;
import com.bytechef.automation.configuration.config.ProjectIntTestConfigurationSharedMocks;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.automation.configuration.dto.ProjectDeploymentWorkflowDTO;
import com.bytechef.automation.configuration.repository.ProjectDeploymentRepository;
import com.bytechef.automation.configuration.repository.ProjectDeploymentWorkflowRepository;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.ProjectWorkflowRepository;
import com.bytechef.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.automation.configuration.util.ProjectDeploymentFacadeHelper;
import com.bytechef.platform.category.repository.CategoryRepository;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.domain.ComponentConnection;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.facade.ComponentConnectionFacade;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.tag.repository.TagRepository;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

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
class ProjectDeploymentConnectionVersionIntTest {

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ComponentConnectionFacade componentConnectionFacade;

    @Autowired
    private ComponentDefinitionService componentDefinitionService;

    @Autowired
    private JobFacade jobFacade;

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
    private TagRepository tagRepository;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    private ProjectDeploymentFacadeHelper projectDeploymentFacadeHelper;
    private Workspace workspace;

    @AfterEach
    void afterEach() {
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

        when(principalJobService.getJobIds(any(), any(), any(), any(), any(), any(), anyBoolean(), anyInt()))
            .thenReturn(Page.empty());
        when(componentDefinitionService.fetchComponentDefinition(anyString(), anyInt()))
            .thenReturn(Optional.of(mock(ComponentDefinition.class)));
    }

    @Test
    void testUpdateProjectVersionStopsRunningJobsWhenOnlyTheConnectionsOfTheNewVersionDiffer() {
        doCallRealMethod().when(componentConnectionFacade)
            .getRequiredComponentConnections(any());

        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        projectDeploymentFacadeHelper.addTestWorkflow(
            projectDTO,
            "{\"label\": \"Test Workflow\", \"triggers\": [], " +
                "\"tasks\": [{\"name\": \"aiAgent_1\", \"type\": \"aiAgent/v1/chat\"}]}");

        projectFacade.publishProject(projectDTO.id(), "Published v1 for test", false);
        projectFacade.publishProject(projectDTO.id(), "Published v2 for test", false);

        ProjectWorkflow v1ProjectWorkflow = projectWorkflowRepository.findAllByProjectIdAndProjectVersion(
            projectDTO.id(), 1)
            .getFirst();
        ProjectWorkflow v2ProjectWorkflow = projectWorkflowRepository.findAllByProjectIdAndProjectVersion(
            projectDTO.id(), 2)
            .getFirst();

        String v1WorkflowId = v1ProjectWorkflow.getWorkflowId();
        String v2WorkflowId = v2ProjectWorkflow.getWorkflowId();

        when(componentConnectionFacade.getComponentConnections(eq(v1WorkflowId), any(WorkflowTask.class)))
            .thenReturn(List.of(new ComponentConnection("slack", 1, "aiAgent_1", "slack", false)));
        when(componentConnectionFacade.getComponentConnections(eq(v2WorkflowId), any(WorkflowTask.class)))
            .thenReturn(List.of(new ComponentConnection("gmail", 1, "aiAgent_1", "gmail", false)));

        long deploymentId = projectDeploymentFacade.createProjectDeployment(
            ProjectDeploymentDTO.builder()
                .projectId(projectDTO.id())
                .name("Connections of two versions")
                .environment(Environment.DEVELOPMENT)
                .projectVersion(1)
                .projectDeploymentWorkflows(
                    List.of(
                        new ProjectDeploymentWorkflowDTO(
                            List.of(), null, null, Map.of(), true, null, null, null, null, null, null, null, null, 0,
                            v1WorkflowId, v1ProjectWorkflow.getUuidAsString())))
                .build());

        projectDeploymentFacade.enableProjectDeployment(deploymentId, true);

        List<Long> runningJobIds = List.of(101L);

        when(
            principalJobService.getJobIds(
                eq(Job.Status.STARTED), eq(null), eq(null), eq(List.of(deploymentId)), eq(PlatformType.AUTOMATION),
                argThat(workflowIds -> workflowIds.contains(v1WorkflowId)), eq(false), eq(0)))
                    .thenReturn(new PageImpl<>(runningJobIds, PageRequest.of(0, 20), runningJobIds.size()));

        updateProjectDeploymentVersion(
            projectDeploymentFacade.getProjectDeployment(deploymentId), projectDTO, 2, v2ProjectWorkflow);

        verify(jobFacade).stopJob(101L);
        verify(componentConnectionFacade, atLeastOnce()).getComponentConnections(
            eq(v1WorkflowId), any(WorkflowTask.class));
        verify(componentConnectionFacade, atLeastOnce()).getComponentConnections(
            eq(v2WorkflowId), any(WorkflowTask.class));
    }

    private void updateProjectDeploymentVersion(
        ProjectDeploymentDTO projectDeploymentDTO, ProjectDTO projectDTO, int projectVersion,
        ProjectWorkflow projectWorkflow) {

        ProjectDeploymentWorkflowDTO enabledWorkflowDTO = new ProjectDeploymentWorkflowDTO(
            List.of(), null, null, Map.of(), true, null, null, null, null, null, null, null, null, 0,
            projectWorkflow.getWorkflowId(), projectWorkflow.getUuidAsString());

        ProjectDeploymentDTO currentDeployment = projectDeploymentFacade.getProjectDeployment(
            projectDeploymentDTO.id());

        ProjectDeploymentDTO updateDTO = ProjectDeploymentDTO.builder()
            .id(projectDeploymentDTO.id())
            .projectId(projectDTO.id())
            .name(projectDeploymentDTO.name())
            .enabled(true)
            .environment(projectDeploymentDTO.environment())
            .projectVersion(projectVersion)
            .projectDeploymentWorkflows(List.of(enabledWorkflowDTO))
            .version(currentDeployment.version())
            .build();

        projectDeploymentFacade.updateProjectDeployment(updateDTO);
    }
}
