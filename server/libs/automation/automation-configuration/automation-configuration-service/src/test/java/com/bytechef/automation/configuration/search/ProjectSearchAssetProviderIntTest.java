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

package com.bytechef.automation.configuration.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.repository.WorkflowCrudRepository;
import com.bytechef.automation.configuration.config.ProjectIntTestConfiguration;
import com.bytechef.automation.configuration.config.ProjectIntTestConfigurationSharedMocks;
import com.bytechef.automation.configuration.config.TestOwnerContributors;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.dto.ProjectWorkflowDTO;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.ProjectWorkflowRepository;
import com.bytechef.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.automation.configuration.util.ProjectDeploymentFacadeHelper;
import com.bytechef.platform.category.repository.CategoryRepository;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.tag.repository.TagRepository;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = ProjectIntTestConfiguration.class, properties = "bytechef.workflow.repository.jdbc.enabled=true")
@Import(PostgreSQLContainerConfiguration.class)
@ProjectIntTestConfigurationSharedMocks
class ProjectSearchAssetProviderIntTest {

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProjectDeploymentFacadeHelper projectDeploymentFacadeHelper;

    @Autowired
    private ProjectFacade projectFacade;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private ProjectSearchAssetProvider projectSearchAssetProvider;

    @Autowired
    private ProjectWorkflowRepository projectWorkflowRepository;

    @Autowired
    private TagRepository tagRepository;

    @Autowired
    private TestOwnerContributors testOwnerContributors;

    @Autowired
    private WorkflowCrudRepository workflowRepository;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    private Workspace workspace;

    @BeforeEach
    void beforeEach() {
        SecurityContextHolder.getContext()
            .setAuthentication(
                new UsernamePasswordAuthenticationToken(
                    "admin", "n/a", List.of(new SimpleGrantedAuthority(AuthorityConstants.ADMIN))));

        workspace = workspaceRepository.save(new Workspace("test"));
    }

    @AfterEach
    void afterEach() {
        projectWorkflowRepository.deleteAll();
        projectRepository.deleteAll();

        for (Workflow workflow : workflowRepository.findAll()) {
            workflowRepository.deleteById(workflow.getId());
        }

        workspaceRepository.deleteAll();
        categoryRepository.deleteAll();
        tagRepository.deleteAll();

        SecurityContextHolder.clearContext();
    }

    @Test
    void testReturnsOnlyCallerWorkspaceProjectsUpToLimit() {
        Workspace foreignWorkspace = workspaceRepository.save(new Workspace("foreign"));

        createProjectWithWorkflow(foreignWorkspace);

        List<Long> ownProjectIds = List.of(
            createProjectWithWorkflow(workspace), createProjectWithWorkflow(workspace),
            createProjectWithWorkflow(workspace));

        assertThat(projectSearchAssetProvider.search("test project", 2, Set.of(workspace.getId())))
            .extracting(ProjectSearchResult::id)
            .hasSize(2)
            .isSubsetOf(ownProjectIds);
    }

    @Test
    void testHidesEmbeddedOwnedProjects() {
        long automationProjectId = createProjectWithWorkflow(workspace);
        long connectedUserProjectId = createProjectWithWorkflow(workspace);
        long plainProjectId = createProjectWithWorkflow(workspace);

        testOwnerContributors.addAutomationProjectId(automationProjectId);
        testOwnerContributors.addConnectedUserId(connectedUserProjectId);

        assertThat(projectSearchAssetProvider.search("test project", 10, Set.of(workspace.getId())))
            .extracting(ProjectSearchResult::id)
            .containsExactly(plainProjectId);
    }

    @Test
    void testResultCarriesTheProjectWorkflowId() {
        long projectId = createProjectWithWorkflow(workspace);

        List<ProjectWorkflow> projectWorkflows = projectWorkflowRepository.findAllByProjectId(projectId);

        assertThat(projectWorkflows).hasSize(1);

        ProjectWorkflow projectWorkflow = projectWorkflows.getFirst();

        assertThat(projectSearchAssetProvider.search("test project", 10, Set.of(workspace.getId())))
            .singleElement()
            .extracting(ProjectSearchResult::projectWorkflowId)
            .isEqualTo(projectWorkflow.getId());
    }

    @Test
    void testProjectWithoutWorkflowIsFoundWithoutProjectWorkflowId() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        assertThat(projectSearchAssetProvider.search("test project", 10, Set.of(workspace.getId())))
            .singleElement()
            .satisfies(projectSearchResult -> {
                assertThat(projectSearchResult.id()).isEqualTo(projectDTO.id());
                assertThat(projectSearchResult.projectWorkflowId()).isNull();
            });
    }

    @Test
    void testProjectWorkflowIdSkipsGeneratedWorkflows() {
        long projectId = createProjectWithWorkflow(workspace);

        ProjectWorkflow ordinaryProjectWorkflow = projectWorkflowRepository.findAllByProjectId(projectId)
            .getFirst();

        long generatedProjectId = createProjectWithWorkflow(workspace);

        ProjectWorkflow generatedProjectWorkflow = projectWorkflowRepository.findAllByProjectId(generatedProjectId)
            .getFirst();

        projectWorkflowRepository.deleteById(generatedProjectWorkflow.getId());
        projectWorkflowRepository.save(
            new ProjectWorkflow(
                generatedProjectId, generatedProjectWorkflow.getProjectVersion(),
                generatedProjectWorkflow.getWorkflowId(), generatedProjectWorkflow.getUuid(),
                ProjectWorkflowType.DATA_SYNC));

        assertThat(projectSearchAssetProvider.search("test project", 10, Set.of(workspace.getId())))
            .extracting(ProjectSearchResult::id, ProjectSearchResult::projectWorkflowId)
            .containsExactlyInAnyOrder(
                tuple(projectId, ordinaryProjectWorkflow.getId()), tuple(generatedProjectId, null));
    }

    @Test
    void testProjectWithTwoWorkflowsPointsToTheLowestProjectWorkflowId() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectWorkflowDTO firstProjectWorkflowDTO = projectDeploymentFacadeHelper.addTestWorkflow(projectDTO);
        ProjectWorkflowDTO secondProjectWorkflowDTO = projectDeploymentFacadeHelper.addTestWorkflow(projectDTO);

        long lowestProjectWorkflowId = Math.min(
            firstProjectWorkflowDTO.getProjectWorkflowId(), secondProjectWorkflowDTO.getProjectWorkflowId());

        assertThat(projectSearchAssetProvider.search("test project", 10, Set.of(workspace.getId())))
            .singleElement()
            .extracting(ProjectSearchResult::projectWorkflowId)
            .isEqualTo(lowestProjectWorkflowId);
    }

    @Test
    void testProjectWorkflowIdComesFromTheCurrentProjectVersion() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspace.getId());

        ProjectWorkflowDTO publishedProjectWorkflowDTO = projectDeploymentFacadeHelper.addTestWorkflow(projectDTO);

        projectFacade.publishProject(projectDTO.id(), "Published for test", false);

        projectWorkflowRepository.deleteById(publishedProjectWorkflowDTO.getProjectWorkflowId());

        ProjectWorkflowDTO currentProjectWorkflowDTO = projectDeploymentFacadeHelper.addTestWorkflow(projectDTO);

        projectDeploymentFacadeHelper.addTestWorkflow(projectDTO);

        List<ProjectWorkflow> previousVersionProjectWorkflows =
            projectWorkflowRepository.findAllByProjectIdAndProjectVersion(projectDTO.id(), 1);

        assertThat(previousVersionProjectWorkflows)
            .singleElement()
            .extracting(ProjectWorkflow::getId)
            .satisfies(projectWorkflowId -> assertThat(projectWorkflowId)
                .isLessThan(currentProjectWorkflowDTO.getProjectWorkflowId()));

        assertThat(projectSearchAssetProvider.search("test project", 10, Set.of(workspace.getId())))
            .singleElement()
            .extracting(ProjectSearchResult::projectWorkflowId)
            .isEqualTo(currentProjectWorkflowDTO.getProjectWorkflowId());
    }

    private long createProjectWithWorkflow(Workspace projectWorkspace) {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(projectWorkspace.getId());

        projectDeploymentFacadeHelper.addTestWorkflow(projectDTO);

        return projectDTO.id();
    }
}
