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

package com.bytechef.automation.configuration.workflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.repository.WorkflowCrudRepository;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.config.ProjectIntTestConfiguration;
import com.bytechef.automation.configuration.config.ProjectIntTestConfigurationSharedMocks;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.ProjectWorkflowRepository;
import com.bytechef.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.platform.configuration.workflow.WorkflowOwner;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.Map;
import org.apache.commons.lang3.Validate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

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
class ProjectWorkflowOwnerContributorIntTest {

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private ProjectWorkflowRepository projectWorkflowRepository;

    @Autowired
    private ProjectWorkflowService projectWorkflowService;

    @Autowired
    private WorkflowCrudRepository workflowCrudRepository;

    @Autowired
    private WorkflowService workflowService;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    private long projectId;
    private long workspaceId;
    private String publishedWorkflowId;
    private String draftWorkflowId;

    @AfterEach
    void afterEach() {
        projectWorkflowRepository.deleteAll();

        workflowCrudRepository.findAll()
            .forEach(workflow -> workflowCrudRepository.deleteById(workflow.getId()));

        projectRepository.deleteAll();
        workspaceRepository.deleteAll();
    }

    @BeforeEach
    void beforeEach() {
        Workspace workspace = workspaceRepository.save(new Workspace("test"));

        workspaceId = Validate.notNull(workspace.getId(), "id");

        Project project = projectRepository.save(
            Project.builder()
                .name("Support")
                .workspaceId(workspace.getId())
                .build());

        projectId = Validate.notNull(project.getId(), "id");

        publishedWorkflowId = addWorkflow(1, "Handle refund");

        projectService.publishProject(projectId, "v1", false, true);

        draftWorkflowId = addWorkflow(2, "Handle refund 2");
    }

    @Test
    void testDraftWorkflowIdsLeaveOutPublishedVersions() {
        assertThat(contributor(true).getDraftWorkflowIds()).containsExactly(draftWorkflowId);
    }

    @Test
    void testOwnersOfPublishedAndDraftWorkflows() {
        List<WorkflowOwner> workflowOwners = contributor(true).getWorkflowOwners(
            List.of(publishedWorkflowId, draftWorkflowId, "unknown"));

        assertThat(workflowOwners).containsExactlyInAnyOrder(
            new WorkflowOwner(publishedWorkflowId, "Handle refund", "PROJECT", "Support", 1, false, true),
            new WorkflowOwner(draftWorkflowId, "Handle refund 2", "PROJECT", "Support", 2, true, true));
    }

    @Test
    void testOwnerIsNotVisibleWithoutTheViewScope() {
        assertThat(contributor(false).getWorkflowOwners(List.of(publishedWorkflowId)))
            .extracting(WorkflowOwner::visible)
            .containsExactly(false);
    }

    @Test
    void testOwnerIsNotVisibleWhenTheProjectHasNoWorkspace() {
        Project project = new Project();

        project.setId(projectId);
        project.setName("Support");

        ProjectService projectServiceWithoutWorkspace = mock(ProjectService.class);

        when(projectServiceWithoutWorkspace.getProjects(List.of(projectId))).thenReturn(List.of(project));

        assertThat(
            contributor(true, projectServiceWithoutWorkspace).getWorkflowOwners(List.of(publishedWorkflowId)))
                .extracting(WorkflowOwner::visible)
                .containsExactly(false);
    }

    private String addWorkflow(int projectVersion, String label) {
        Workflow workflow = workflowService.create(
            "{\"label\":\"" + label + "\",\"tasks\":[]}", Workflow.Format.JSON, Workflow.SourceType.JDBC);

        projectWorkflowService.addWorkflow(projectId, projectVersion, workflow.getId());

        return workflow.getId();
    }

    private ProjectWorkflowOwnerContributor contributor(boolean granted) {
        return contributor(granted, projectService);
    }

    private ProjectWorkflowOwnerContributor contributor(boolean granted, ProjectService projectService) {
        PermissionService permissionService = mock(PermissionService.class);

        when(permissionService.hasWorkspaceScope(eq(workspaceId), eq("WORKFLOW_VIEW"))).thenReturn(granted);

        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory(
            Map.of("permissionService", permissionService));

        return new ProjectWorkflowOwnerContributor(
            beanFactory.getBeanProvider(PermissionService.class), projectService, projectWorkflowService,
            workflowService);
    }
}
