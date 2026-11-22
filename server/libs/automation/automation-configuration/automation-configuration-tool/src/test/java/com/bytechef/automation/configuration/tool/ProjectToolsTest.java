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

package com.bytechef.automation.configuration.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ai.copilot.tool.context.AgentToolInvocationContext;
import com.bytechef.ai.copilot.tool.context.ScopedProjectToolContext;
import com.bytechef.automation.ai.tool.WorkspaceScopeResolver;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.ownership.ProjectOwner;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.tool.model.ProjectDetailInfo;
import com.bytechef.automation.configuration.tool.model.ProjectInfo;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.category.service.CategoryService;
import com.bytechef.platform.component.tool.ScopedConnectionGuard;
import com.bytechef.platform.tag.service.TagService;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

/**
 * @author Ivica Cardic
 */
@ExtendWith(MockitoExtension.class)
class ProjectToolsTest {

    private static final long FOREIGN_WORKSPACE_ID = 2L;
    private static final long WORKSPACE_ID = 1L;

    @Mock
    private CategoryService categoryService;

    @Mock
    private ProjectDeploymentService projectDeploymentService;

    @Mock
    private ProjectFacade projectFacade;

    @Mock
    private ProjectService projectService;

    @Mock
    private TagService tagService;

    @Mock
    private ToolContext toolContext;

    @Mock
    private WorkspaceScopeResolver workspaceScopeResolver;

    @BeforeEach
    void beforeEachAllowViewingTheWorkspaceProjects() {
        lenient().when(projectFacade.getWorkspaceProjects(any(), any(), anyBoolean(), any(), any(), any(), anyLong()))
            .thenReturn(List.of(viewableProjectDTO(7L), viewableProjectDTO(42L)));
    }

    @Nested
    class ScopedProjectTest {

        private static final long OWN_PROJECT_ID = 1114L;

        @Test
        void testScopedRunListsOnlyItsOwnProject() {
            Project project = project(OWN_PROJECT_ID, WORKSPACE_ID);

            when(projectService.getProject(OWN_PROJECT_ID)).thenReturn(project);

            List<ProjectInfo> projectInfos = newTools().listProjects(null, scopedToolContext());

            assertThat(projectInfos).extracting(ProjectInfo::id)
                .containsExactly(OWN_PROJECT_ID);
            verify(projectService, never()).getWorkspaceProjectIds(anyLong(), anySet());
            verify(workspaceScopeResolver, never()).resolveWorkspace(any(), any());
        }

        @Test
        void testScopedRunCannotReadAnotherProject() {
            ProjectTools projectTools = newTools();

            assertThatCode(() -> projectTools.getProject(7L, null, scopedToolContext()))
                .isInstanceOf(ExecutionException.class)
                .hasMessage(ScopedProjectGuard.OUT_OF_SCOPE_MESSAGE);

            verify(projectService, never()).getProjectVersions(anyLong());
        }

        @Test
        void testScopedRunCannotCreateChangeDeleteOrPublishProjects() {
            ProjectTools projectTools = newTools();

            assertThatCode(() -> projectTools.createProject("name", null, null, null, null, scopedToolContext()))
                .isInstanceOf(ExecutionException.class)
                .hasMessage(ScopedProjectGuard.PROJECT_CHANGE_MESSAGE);
            assertThatCode(
                () -> projectTools.updateProject(OWN_PROJECT_ID, "name", null, null, null, null, scopedToolContext()))
                    .isInstanceOf(ExecutionException.class)
                    .hasMessage(ScopedProjectGuard.PROJECT_CHANGE_MESSAGE);
            assertThatCode(() -> projectTools.deleteProject(OWN_PROJECT_ID, null, scopedToolContext()))
                .isInstanceOf(ExecutionException.class)
                .hasMessage(ScopedProjectGuard.PROJECT_CHANGE_MESSAGE);
            assertThatCode(() -> projectTools.publishProject(OWN_PROJECT_ID, null, null, scopedToolContext()))
                .isInstanceOf(ExecutionException.class)
                .hasMessage(ScopedProjectGuard.PROJECT_CHANGE_MESSAGE);

            verify(projectService, never()).create(any());
            verify(projectFacade, never()).updateProject(any());
            verify(projectFacade, never()).deleteProject(anyLong());
            verify(projectFacade, never()).publishProject(anyLong(), any(), anyBoolean());
        }

        @Test
        void testRunThatSkipsAuthorizationWithoutAScopedProjectCannotListProjects() {
            ToolContext toolContext = new ToolContext(
                AgentToolInvocationContext.builder()
                    .authentication(new UsernamePasswordAuthenticationToken("1234567890", null, List.of()))
                    .skipAutomationAuthorization(true)
                    .build()
                    .toToolContext());

            ProjectTools projectTools = newTools();

            assertThatCode(() -> projectTools.listProjects(null, toolContext))
                .isInstanceOf(ExecutionException.class)
                .hasMessage(ScopedProjectGuard.UNSCOPED_MESSAGE);

            verify(workspaceScopeResolver, never()).resolveWorkspace(any(), any());
        }

        private ToolContext scopedToolContext() {
            return new ToolContext(
                Map.of(ScopedProjectToolContext.TOOL_CONTEXT_SCOPED_PROJECT_ID_KEY, OWN_PROJECT_ID));
        }
    }

    @Nested
    class WorkspaceScopeTest {

        @Test
        void testListProjectsListsOnlyTheResolvedWorkspaceProjects() {
            resolveWorkspace(WORKSPACE_ID);

            Project project = project(7L, WORKSPACE_ID);

            when(projectService.getWorkspaceProjectIds(WORKSPACE_ID,
                EnumSet.allOf(ProjectOwner.class)))
                    .thenReturn(List.of(7L));
            when(projectService.getProjects(List.of(7L))).thenReturn(List.of(project));

            List<ProjectInfo> projectInfos = newTools().listProjects(null, toolContext);

            assertThat(projectInfos).extracting(ProjectInfo::id)
                .containsExactly(7L);
            verify(projectService, never()).getProjects();
        }

        @Test
        void testListProjectsFailsClosedWhenTheWorkspaceIsRejected() {
            when(workspaceScopeResolver.resolveWorkspace(null, toolContext))
                .thenReturn(new WorkspaceScopeResolver.Rejected("{\"error\":\"workspace_required\"}"));

            ProjectTools projectTools = newTools();

            assertThatCode(() -> projectTools.listProjects(null, toolContext))
                .isInstanceOf(ExecutionException.class)
                .hasMessageContaining("workspace_required");

            verify(projectService, never()).getWorkspaceProjectIds(anyLong(), anySet());
            verify(projectService, never()).getProjects();
        }

        @Test
        void testSearchProjectsSearchesOnlyTheResolvedWorkspaceProjects() {
            resolveWorkspace(WORKSPACE_ID);

            when(projectService.getWorkspaceProjectIds(WORKSPACE_ID,
                EnumSet.allOf(ProjectOwner.class)))
                    .thenReturn(List.of(7L));
            when(projectService.getProjects(List.of(7L))).thenReturn(List.of(project(7L, WORKSPACE_ID)));

            List<ProjectInfo> projectInfos = newTools().searchProjects("project", null, toolContext);

            assertThat(projectInfos).hasSize(1);
            verify(projectService, never()).getProjects();
        }

        @Test
        void testGetProjectReadsAProjectOfTheWorkspace() {
            resolveWorkspace(WORKSPACE_ID);

            when(projectService.fetchProject(7L)).thenReturn(Optional.of(project(7L, WORKSPACE_ID)));
            when(projectService.getProjectVersions(7L)).thenReturn(List.of());

            ProjectDetailInfo projectDetailInfo = newTools().getProject(7L, null, toolContext);

            assertThat(projectDetailInfo.id()).isEqualTo(7L);
        }

        @Test
        void testGetProjectRejectsAProjectOfAnotherWorkspace() {
            resolveWorkspace(WORKSPACE_ID);

            when(projectService.fetchProject(7L)).thenReturn(Optional.of(project(7L, FOREIGN_WORKSPACE_ID)));

            ProjectTools projectTools = newTools();

            assertThatCode(() -> projectTools.getProject(7L, null, toolContext))
                .isInstanceOf(ExecutionException.class)
                .hasMessageContaining("Project 7 not found in workspace " + WORKSPACE_ID);

            verify(projectService, never()).getProjectVersions(anyLong());
        }

        @Test
        void testGetProjectStatusRejectsAProjectOfAnotherWorkspace() {
            resolveWorkspace(WORKSPACE_ID);

            when(projectService.fetchProject(7L)).thenReturn(Optional.of(project(7L, FOREIGN_WORKSPACE_ID)));

            ProjectTools projectTools = newTools();

            assertThatCode(() -> projectTools.getProjectStatus(7L, null, toolContext))
                .isInstanceOf(ExecutionException.class);

            verify(projectDeploymentService, never()).getProjectDeployments(anyLong());
        }

        @Test
        void testCreateProjectCreatesTheProjectInTheResolvedWorkspaceThroughTheFacade() {
            resolveWorkspace(WORKSPACE_ID);

            when(projectFacade.createProject(any(ProjectDTO.class))).thenReturn(42L);
            when(projectService.getProject(42L)).thenReturn(project(42L, WORKSPACE_ID));

            newTools().createProject("project", null, null, null, null, toolContext);

            ArgumentCaptor<ProjectDTO> projectDTOArgumentCaptor = ArgumentCaptor.forClass(ProjectDTO.class);

            verify(projectFacade).createProject(projectDTOArgumentCaptor.capture());

            ProjectDTO projectDTO = projectDTOArgumentCaptor.getValue();

            assertThat(projectDTO.workspaceId()).isEqualTo(WORKSPACE_ID);
            assertThat(projectDTO.name()).isEqualTo("project");
            verify(projectService, never()).create(any(Project.class));
        }

        @Test
        void testCreateProjectIsRejectedWithoutTheProjectCreateScope() {
            resolveWorkspace(WORKSPACE_ID);

            when(projectFacade.createProject(any(ProjectDTO.class)))
                .thenThrow(new AccessDeniedException("Access Denied"));

            ProjectTools projectTools = newTools();

            assertThatCode(() -> projectTools.createProject("project", null, null, null, null, toolContext))
                .isInstanceOf(ExecutionException.class)
                .hasMessageContaining("Access Denied");

            verify(projectService, never()).create(any(Project.class));
            verify(projectService, never()).getProject(anyLong());
        }

        @Test
        void testUpdateProjectRejectsAProjectOfAnotherWorkspace() {
            resolveWorkspace(WORKSPACE_ID);

            when(projectService.fetchProject(7L)).thenReturn(Optional.of(project(7L, FOREIGN_WORKSPACE_ID)));

            ProjectTools projectTools = newTools();

            assertThatCode(() -> projectTools.updateProject(7L, "renamed", null, null, null, null, toolContext))
                .isInstanceOf(ExecutionException.class);

            verify(projectFacade, never()).updateProject(any());
        }

        @Test
        void testDeleteProjectRejectsAProjectOfAnotherWorkspace() {
            resolveWorkspace(WORKSPACE_ID);

            when(projectService.fetchProject(7L)).thenReturn(Optional.of(project(7L, FOREIGN_WORKSPACE_ID)));

            ProjectTools projectTools = newTools();

            assertThatCode(() -> projectTools.deleteProject(7L, null, toolContext))
                .isInstanceOf(ExecutionException.class);

            verify(projectFacade, never()).deleteProject(anyLong());
        }

        @Test
        void testPublishProjectRejectsAProjectOfAnotherWorkspace() {
            resolveWorkspace(WORKSPACE_ID);

            when(projectService.fetchProject(7L)).thenReturn(Optional.of(project(7L, FOREIGN_WORKSPACE_ID)));

            ProjectTools projectTools = newTools();

            assertThatCode(() -> projectTools.publishProject(7L, null, null, toolContext))
                .isInstanceOf(ExecutionException.class);

            verify(projectFacade, never()).publishProject(anyLong(), any(), anyBoolean());
        }
    }

    private void resolveWorkspace(long workspaceId) {
        when(workspaceScopeResolver.resolveWorkspace(null, toolContext))
            .thenReturn(new WorkspaceScopeResolver.Resolved(workspaceId, 0L));
    }

    private ProjectTools newTools() {
        return new ProjectTools(
            categoryService, projectDeploymentService, projectFacade, projectService,
            new ScopedProjectGuard(
                projectFacade, mock(ProjectOwnershipService.class), projectService, mock(ProjectWorkflowService.class),
                mock(ScopedConnectionGuard.class),
                workspaceScopeResolver),
            tagService);
    }

    private static Project project(long projectId, long workspaceId) {
        return Project.builder()
            .id(projectId)
            .name("project-" + projectId)
            .workspaceId(workspaceId)
            .build();
    }

    private static ProjectDTO viewableProjectDTO(long projectId) {
        return ProjectDTO.builder()
            .id(projectId)
            .name("project-" + projectId)
            .build();
    }
}
