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

package com.bytechef.automation.configuration.subflow;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.repository.WorkflowCrudRepository;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.config.ProjectIntTestConfiguration;
import com.bytechef.automation.configuration.config.ProjectIntTestConfigurationSharedMocks;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.ProjectWorkflowRepository;
import com.bytechef.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.platform.component.constant.WorkflowConstants;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowDataSource;
import com.bytechef.platform.workflow.task.dispatcher.subflow.domain.SubflowEntry;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import org.apache.commons.lang3.Validate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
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
class SubflowDataSourceIntTest {

    private static final String CALLABLE_WORKFLOW_DEFINITION =
        "{\"label\":\"%s\",\"triggers\":[{\"name\":\"trigger_1\",\"type\":\"workflow/v1/newWorkflowCall\"}],\"tasks\":[]}";

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private ProjectWorkflowRepository projectWorkflowRepository;

    @Autowired
    private ProjectWorkflowService projectWorkflowService;

    @Autowired
    private SubflowDataSource subflowDataSource;

    @Autowired
    private WorkflowCrudRepository workflowCrudRepository;

    @Autowired
    private WorkflowService workflowService;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    private Project project;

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

        project = projectRepository.save(
            Project.builder()
                .name("project")
                .workspaceId(workspace.getId())
                .build());
    }

    @Test
    void testGetSubWorkflowsExcludesAiAgentWorkflows() {
        ProjectWorkflow callableProjectWorkflow = addCallableWorkflow("callable", ProjectWorkflowType.WORKFLOW);

        addCallableWorkflow("agent", ProjectWorkflowType.AI_AGENT);

        assertThat(
            subflowDataSource.getSubWorkflows(PlatformType.AUTOMATION, WorkflowConstants.NEW_WORKFLOW_CALL, null))
                .containsExactly(new SubflowEntry(callableProjectWorkflow.getUuidAsString(), "project > callable"));
    }

    private ProjectWorkflow addCallableWorkflow(String label, ProjectWorkflowType projectWorkflowType) {
        Workflow workflow = workflowService.create(
            CALLABLE_WORKFLOW_DEFINITION.formatted(label), Workflow.Format.JSON, Workflow.SourceType.JDBC);

        return projectWorkflowService.addWorkflow(
            Validate.notNull(project.getId(), "id"), project.getLastProjectVersion(), workflow.getId(),
            projectWorkflowType);
    }
}
