/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.ai.tool.AutomationToolInvocationContext;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.ee.automation.configuration.dto.CodeWorkflowSourceDTO;
import com.bytechef.ee.automation.configuration.facade.ProjectCodeWorkflowFacade;
import com.bytechef.ee.automation.configuration.tool.CodeWorkflowTools.CodeWorkflowSourceSaveInfo;
import com.bytechef.ee.automation.configuration.tool.config.CodeWorkflowToolIntTestConfiguration;
import com.bytechef.ee.automation.configuration.tool.exception.CodeWorkflowToolErrorType;
import com.bytechef.ee.platform.codeworkflow.configuration.domain.CodeWorkflowContainer.Language;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.graalvm.polyglot.Context;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@Import(PostgreSQLContainerConfiguration.class)
@SpringBootTest(classes = CodeWorkflowToolIntTestConfiguration.class)
@Timeout(120)
class CodeWorkflowToolsIntTest {

    private static final long OTHER_WORKSPACE_ID = 9302;
    private static final long WORKSPACE_ID = 9301;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoSpyBean
    private ProjectCodeWorkflowFacade projectCodeWorkflowFacade;

    @Autowired
    private ProjectCodeWorkflowInfoSupplier projectCodeWorkflowInfoSupplier;

    @Autowired
    private ProjectService projectService;

    private CodeWorkflowTools codeWorkflowTools;
    private ReadCodeWorkflowTools readCodeWorkflowTools;
    private WorkspaceFacade workspaceFacade;

    @BeforeEach
    void beforeEach() {
        authenticate(AuthorityConstants.ADMIN);

        for (long workspaceId : List.of(WORKSPACE_ID, OTHER_WORKSPACE_ID)) {
            jdbcTemplate.update(
                "INSERT INTO workspace " +
                    "(id, name, created_date, created_by, last_modified_date, last_modified_by, version) " +
                    "VALUES (?, ?, CURRENT_TIMESTAMP, 'test', CURRENT_TIMESTAMP, 'test', 0)",
                workspaceId, "code-workflow-tool-workspace-" + workspaceId);
        }

        workspaceFacade = mock(WorkspaceFacade.class);

        codeWorkflowTools = new CodeWorkflowTools(projectCodeWorkflowFacade, workspaceFacade);
        readCodeWorkflowTools = new ReadCodeWorkflowTools(
            projectCodeWorkflowFacade, projectCodeWorkflowInfoSupplier, workspaceFacade);
    }

    @AfterEach
    void afterEach() {
        jdbcTemplate.execute("TRUNCATE TABLE project, code_workflow_container, workflow CASCADE");

        for (long workspaceId : List.of(WORKSPACE_ID, OTHER_WORKSPACE_ID)) {
            jdbcTemplate.update("DELETE FROM workspace WHERE id = ?", workspaceId);
        }

        SecurityContextHolder.clearContext();
    }

    @Test
    void testCreateCodeWorkflowReturnsConfirmationMessage() {
        String result = codeWorkflowTools.createCodeWorkflow(
            WORKSPACE_ID, "my-code-project", "JAVASCRIPT", workspaceToolContext(WORKSPACE_ID));

        Project project = getProject("my-code-project", WORKSPACE_ID);

        verify(projectCodeWorkflowFacade).createEmptyCodeWorkflow(WORKSPACE_ID, "my-code-project", Language.JAVASCRIPT);
        assertThat(result).isEqualTo("Created code workflow project " + project.getId() + " (my-code-project).");
    }

    @Test
    void testCreateCodeWorkflowUsesTheChatWorkspaceWhenWorkspaceIdOmitted() {
        String result = codeWorkflowTools.createCodeWorkflow(
            null, "my-code-project", "JAVASCRIPT", workspaceToolContext(WORKSPACE_ID));

        Project project = getProject("my-code-project", WORKSPACE_ID);

        verify(projectCodeWorkflowFacade).createEmptyCodeWorkflow(WORKSPACE_ID, "my-code-project", Language.JAVASCRIPT);
        assertThat(result).isEqualTo("Created code workflow project " + project.getId() + " (my-code-project).");
    }

    @Test
    void testCreateCodeWorkflowUsesExplicitWorkspaceIdWhenProvided() {
        when(workspaceFacade.getMyWorkspaces()).thenReturn(List.of(new Workspace(OTHER_WORKSPACE_ID, "workspace")));

        String result = codeWorkflowTools.createCodeWorkflow(OTHER_WORKSPACE_ID, "my-code-project", "JAVASCRIPT", null);

        Project project = getProject("my-code-project", OTHER_WORKSPACE_ID);

        verify(projectCodeWorkflowFacade).createEmptyCodeWorkflow(
            OTHER_WORKSPACE_ID, "my-code-project", Language.JAVASCRIPT);
        assertThat(result).isEqualTo("Created code workflow project " + project.getId() + " (my-code-project).");
    }

    @Test
    void testCreateCodeWorkflowAcceptsLanguageNameCaseInsensitively() {
        assumePolyglotAvailable("python");

        codeWorkflowTools.createCodeWorkflow(WORKSPACE_ID, "my-code-project", "python",
            workspaceToolContext(WORKSPACE_ID));

        verify(projectCodeWorkflowFacade).createEmptyCodeWorkflow(WORKSPACE_ID, "my-code-project", Language.PYTHON);
        assertThat(readCodeWorkflowTools.listCodeWorkflows(null, workspaceToolContext(WORKSPACE_ID)))
            .extracting(ReadCodeWorkflowTools.CodeWorkflowProjectInfo::language)
            .containsExactly("PYTHON");
    }

    @Test
    void testCreateCodeWorkflowThrowsExecutionExceptionOnFacadeFailure() {
        codeWorkflowTools.createCodeWorkflow(
            WORKSPACE_ID, "my-code-project", "JAVASCRIPT", workspaceToolContext(WORKSPACE_ID));

        assertThatThrownBy(
            () -> codeWorkflowTools.createCodeWorkflow(
                WORKSPACE_ID, "my-code-project", "JAVASCRIPT", workspaceToolContext(WORKSPACE_ID)))
                    .isInstanceOf(ExecutionException.class)
                    .hasMessage(
                        "Failed to create code workflow project: A project named 'my-code-project' already exists")
                    .extracting(thrown -> ((ExecutionException) thrown).getErrorKey())
                    .isEqualTo(CodeWorkflowToolErrorType.CREATE.getErrorKey());
    }

    @Test
    void testCreateCodeWorkflowReportsTheExceptionTypeInsteadOfItsMessage() {
        ExecutionException executionException = withTableRenamed(
            "project", () -> codeWorkflowTools.createCodeWorkflow(
                WORKSPACE_ID, "my-code-project", "JAVASCRIPT", workspaceToolContext(WORKSPACE_ID)));

        assertThat(executionException.getErrorKey()).isEqualTo(CodeWorkflowToolErrorType.CREATE.getErrorKey());
        assertReportsTheExceptionType(executionException, "Failed to create code workflow project");
    }

    @Test
    void testCreateCodeWorkflowReportsAccessDeniedWithoutItsMessage() {
        authenticate(AuthorityConstants.USER);

        assertThatThrownBy(
            () -> codeWorkflowTools.createCodeWorkflow(
                WORKSPACE_ID, "my-code-project", "JAVASCRIPT", workspaceToolContext(WORKSPACE_ID)))
                    .isInstanceOf(ExecutionException.class)
                    .hasMessage(
                        "Failed to create code workflow project: not permitted, the current user lacks permission " +
                            "for this operation");

        assertThat(projectService.fetchProject("my-code-project", WORKSPACE_ID)).isEmpty();
    }

    @Test
    void testUpdateCodeWorkflowSourceSavesAndRaisesTheVersion() {
        long projectId = createCodeWorkflow("my-code-project", WORKSPACE_ID);

        CodeWorkflowSourceDTO codeWorkflowSourceDTO = projectCodeWorkflowFacade.getCodeWorkflowSource(projectId);

        String updatedSource = updateDescription(codeWorkflowSourceDTO.source());

        CodeWorkflowSourceSaveInfo codeWorkflowSourceSaveInfo = codeWorkflowTools.updateCodeWorkflowSource(
            null, projectId, updatedSource, codeWorkflowSourceDTO.version(), workspaceToolContext(WORKSPACE_ID));

        CodeWorkflowSourceDTO savedCodeWorkflowSourceDTO = projectCodeWorkflowFacade.getCodeWorkflowSource(projectId);

        assertThat(savedCodeWorkflowSourceDTO.source()).isEqualTo(updatedSource);
        assertThat(savedCodeWorkflowSourceDTO.version()).isGreaterThan(codeWorkflowSourceDTO.version());
        assertThat(codeWorkflowSourceSaveInfo)
            .isEqualTo(new CodeWorkflowSourceSaveInfo(projectId, savedCodeWorkflowSourceDTO.version()));
    }

    @Test
    void testUpdateCodeWorkflowSourceRefusesAStaleVersion() {
        long projectId = createCodeWorkflow("my-code-project", WORKSPACE_ID);

        CodeWorkflowSourceDTO codeWorkflowSourceDTO = projectCodeWorkflowFacade.getCodeWorkflowSource(projectId);

        String updatedSource = updateDescription(codeWorkflowSourceDTO.source());

        codeWorkflowTools.updateCodeWorkflowSource(
            null, projectId, updatedSource, codeWorkflowSourceDTO.version(), workspaceToolContext(WORKSPACE_ID));

        assertThatThrownBy(
            () -> codeWorkflowTools.updateCodeWorkflowSource(
                null, projectId, codeWorkflowSourceDTO.source(), codeWorkflowSourceDTO.version(),
                workspaceToolContext(WORKSPACE_ID)))
                    .isInstanceOf(ExecutionException.class)
                    .hasMessageStartingWith("Failed to update code workflow source: ")
                    .hasMessageContaining("read the source again");

        CodeWorkflowSourceDTO savedCodeWorkflowSourceDTO = projectCodeWorkflowFacade.getCodeWorkflowSource(projectId);

        assertThat(savedCodeWorkflowSourceDTO.source()).isEqualTo(updatedSource);
    }

    @Test
    void testUpdateCodeWorkflowSourceWithoutAVersionStillSaves() {
        long projectId = createCodeWorkflow("my-code-project", WORKSPACE_ID);

        CodeWorkflowSourceDTO codeWorkflowSourceDTO = projectCodeWorkflowFacade.getCodeWorkflowSource(projectId);

        String updatedSource = updateDescription(codeWorkflowSourceDTO.source());

        codeWorkflowTools.updateCodeWorkflowSource(
            null, projectId, updatedSource, null, workspaceToolContext(WORKSPACE_ID));

        CodeWorkflowSourceDTO savedCodeWorkflowSourceDTO = projectCodeWorkflowFacade.getCodeWorkflowSource(projectId);

        assertThat(savedCodeWorkflowSourceDTO.source()).isEqualTo(updatedSource);
    }

    @Test
    void testUpdateCodeWorkflowSourceDescribesTheVersionAsTheGuardAgainstOverwritingAnotherEdit() {
        ToolCallback toolCallback = Arrays.stream(ToolCallbacks.from(codeWorkflowTools))
            .filter(curToolCallback -> {
                ToolDefinition toolDefinition = curToolCallback.getToolDefinition();

                return Objects.equals(toolDefinition.name(), "updateCodeWorkflowSource");
            })
            .findFirst()
            .orElseThrow();

        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

        assertThat(toolDefinition.inputSchema()).contains("getCodeWorkflowSource")
            .contains("someone else");
    }

    @Test
    void testUpdateCodeWorkflowSourceKeepsAUserFacingMessage() {
        long projectId = createCodeWorkflow("my-code-project", WORKSPACE_ID);

        assertThatThrownBy(
            () -> codeWorkflowTools.updateCodeWorkflowSource(
                null, projectId, "content", null, workspaceToolContext(WORKSPACE_ID)))
                    .isInstanceOf(ExecutionException.class)
                    .hasMessageStartingWith(
                        "Failed to update code workflow source: Failed to load code workflow source: ")
                    .extracting(thrown -> ((ExecutionException) thrown).getErrorKey())
                    .isEqualTo(CodeWorkflowToolErrorType.UPDATE_SOURCE.getErrorKey());
    }

    @Test
    void testUpdateCodeWorkflowSourceReportsTheExceptionTypeInsteadOfItsMessage() {
        long projectId = createCodeWorkflow("my-code-project", WORKSPACE_ID);

        ExecutionException executionException = withTableRenamed(
            "code_workflow_container", () -> codeWorkflowTools.updateCodeWorkflowSource(
                null, projectId, "content", null, workspaceToolContext(WORKSPACE_ID)));

        assertThat(executionException.getErrorKey())
            .isEqualTo(CodeWorkflowToolErrorType.UPDATE_SOURCE.getErrorKey());
        assertReportsTheExceptionType(executionException, "Failed to update code workflow source");
    }

    @Test
    void testUpdateCodeWorkflowSourceRejectsAProjectInAnotherWorkspace() {
        long projectId = createCodeWorkflow("my-code-project", OTHER_WORKSPACE_ID);

        assertThatThrownBy(
            () -> codeWorkflowTools.updateCodeWorkflowSource(
                null, projectId, "content", null, workspaceToolContext(WORKSPACE_ID)))
                    .isInstanceOf(ExecutionException.class)
                    .hasMessage(
                        "Failed to update code workflow source: Code workflow project " + projectId +
                            " was not found in workspace " + WORKSPACE_ID);

        verify(projectCodeWorkflowFacade, never()).updateCodeWorkflowSource(anyLong(), anyString(), any());
    }

    @Test
    void testGetCodeWorkflowSourceReturnsTheSourceWithItsVersion() {
        long projectId = createCodeWorkflow("my-code-project", WORKSPACE_ID);

        CodeWorkflowSourceDTO codeWorkflowSourceDTO =
            readCodeWorkflowTools.getCodeWorkflowSource(null, projectId, workspaceToolContext(WORKSPACE_ID));

        verify(projectCodeWorkflowFacade).getCodeWorkflowSource(projectId);
        assertThat(codeWorkflowSourceDTO.projectId()).isEqualTo(projectId);
        assertThat(codeWorkflowSourceDTO.language()).isEqualTo(Language.JAVASCRIPT);
        assertThat(codeWorkflowSourceDTO.source()).contains("name: \"my-code-project\"")
            .contains("my_workflow");
        assertThat(codeWorkflowSourceDTO.version()).isPositive();
    }

    @Test
    void testGetCodeWorkflowSourceReportsTheExceptionTypeInsteadOfItsMessage() {
        long projectId = createCodeWorkflow("my-code-project", WORKSPACE_ID);

        ExecutionException executionException = withTableRenamed(
            "code_workflow_container",
            () -> readCodeWorkflowTools.getCodeWorkflowSource(null, projectId, workspaceToolContext(WORKSPACE_ID)));

        assertThat(executionException.getErrorKey()).isEqualTo(CodeWorkflowToolErrorType.GET_SOURCE.getErrorKey());
        assertReportsTheExceptionType(executionException, "Failed to get code workflow source");
    }

    @Test
    void testGetCodeWorkflowSourceRejectsAProjectInAnotherWorkspace() {
        long projectId = createCodeWorkflow("my-code-project", OTHER_WORKSPACE_ID);

        assertThatThrownBy(
            () -> readCodeWorkflowTools.getCodeWorkflowSource(null, projectId, workspaceToolContext(WORKSPACE_ID)))
                .isInstanceOf(ExecutionException.class)
                .hasMessage(
                    "Failed to get code workflow source: Code workflow project " + projectId +
                        " was not found in workspace " + WORKSPACE_ID);

        verify(projectCodeWorkflowFacade, never()).getCodeWorkflowSource(anyLong());
    }

    @Test
    void testListCodeWorkflowsReturnsFacadeListWithResolvedLanguage() {
        long projectId = createCodeWorkflow("my-code-project", WORKSPACE_ID);

        List<ReadCodeWorkflowTools.CodeWorkflowProjectInfo> result = readCodeWorkflowTools.listCodeWorkflows(
            null, workspaceToolContext(WORKSPACE_ID));

        verify(projectCodeWorkflowFacade).getCodeWorkflowProjects();
        assertThat(result).containsExactly(
            new ReadCodeWorkflowTools.CodeWorkflowProjectInfo(projectId, "my-code-project", "JAVASCRIPT"));
    }

    @Test
    void testListCodeWorkflowsListsOnlyTheChatWorkspaceProjects() {
        long projectId = createCodeWorkflow("my-code-project", WORKSPACE_ID);

        createCodeWorkflow("other-code-project", OTHER_WORKSPACE_ID);

        List<ReadCodeWorkflowTools.CodeWorkflowProjectInfo> result = readCodeWorkflowTools.listCodeWorkflows(
            null, workspaceToolContext(WORKSPACE_ID));

        assertThat(result).extracting(ReadCodeWorkflowTools.CodeWorkflowProjectInfo::id)
            .containsExactly(projectId);
    }

    @Test
    void testListCodeWorkflowsReportsTheExceptionTypeInsteadOfItsMessage() {
        createCodeWorkflow("my-code-project", WORKSPACE_ID);

        ExecutionException executionException = withTableRenamed(
            "project_code_workflow",
            () -> readCodeWorkflowTools.listCodeWorkflows(null, workspaceToolContext(WORKSPACE_ID)));

        assertThat(executionException.getErrorKey()).isEqualTo(CodeWorkflowToolErrorType.LIST.getErrorKey());
        assertReportsTheExceptionType(executionException, "Failed to list code workflow projects");
    }

    @Test
    void testCreateCodeWorkflowRequiresWorkspaceIdWithoutAChatWorkspace() {
        assertThatThrownBy(() -> codeWorkflowTools.createCodeWorkflow(null, "my-code-project", "JAVASCRIPT", null))
            .isInstanceOf(ExecutionException.class)
            .hasMessageContaining("workspaceId is required")
            .extracting(thrown -> ((ExecutionException) thrown).getErrorKey())
            .isEqualTo(CodeWorkflowToolErrorType.CREATE.getErrorKey());

        assertThat(projectService.fetchProject("my-code-project", WORKSPACE_ID)).isEmpty();
    }

    @Test
    void testCreateCodeWorkflowRejectsAWorkspaceOtherThanTheChatWorkspace() {
        assertThatThrownBy(
            () -> codeWorkflowTools.createCodeWorkflow(
                OTHER_WORKSPACE_ID, "my-code-project", "JAVASCRIPT", workspaceToolContext(WORKSPACE_ID)))
                    .isInstanceOf(ExecutionException.class)
                    .extracting(thrown -> ((ExecutionException) thrown).getErrorKey())
                    .isEqualTo(CodeWorkflowToolErrorType.CREATE.getErrorKey());

        assertThat(projectService.fetchProject("my-code-project", OTHER_WORKSPACE_ID)).isEmpty();
        assertThat(projectService.fetchProject("my-code-project", WORKSPACE_ID)).isEmpty();
    }

    @Test
    void testUpdateCodeWorkflowSourceRequiresWorkspaceIdWithoutAChatWorkspace() {
        long projectId = createCodeWorkflow("my-code-project", WORKSPACE_ID);

        assertThatThrownBy(() -> codeWorkflowTools.updateCodeWorkflowSource(null, projectId, "content", null, null))
            .isInstanceOf(ExecutionException.class)
            .hasMessageContaining("workspaceId is required")
            .extracting(thrown -> ((ExecutionException) thrown).getErrorKey())
            .isEqualTo(CodeWorkflowToolErrorType.UPDATE_SOURCE.getErrorKey());

        verify(projectCodeWorkflowFacade, never()).updateCodeWorkflowSource(anyLong(), anyString(), any());
    }

    @Test
    void testUpdateCodeWorkflowSourceRethrowsAnExecutionExceptionUnchanged() {
        long projectId = createCodeWorkflow("my-code-project", WORKSPACE_ID);

        ExecutionException executionException = new ExecutionException(
            "Source does not compile", CodeWorkflowToolErrorType.UPDATE_SOURCE);

        doThrow(executionException)
            .when(projectCodeWorkflowFacade)
            .updateCodeWorkflowSource(projectId, "content", null);

        assertThatThrownBy(
            () -> codeWorkflowTools.updateCodeWorkflowSource(
                null, projectId, "content", null, workspaceToolContext(WORKSPACE_ID)))
                    .isSameAs(executionException);
    }

    @Test
    void testListCodeWorkflowsRequiresWorkspaceIdWithoutAChatWorkspace() {
        createCodeWorkflow("my-code-project", WORKSPACE_ID);

        assertThatThrownBy(() -> readCodeWorkflowTools.listCodeWorkflows(null, null))
            .isInstanceOf(ExecutionException.class)
            .hasMessageContaining("workspaceId is required");
    }

    @Test
    void testListCodeWorkflowsRejectsAWorkspaceOtherThanTheChatWorkspace() {
        createCodeWorkflow("my-code-project", OTHER_WORKSPACE_ID);

        assertThatThrownBy(
            () -> readCodeWorkflowTools.listCodeWorkflows(OTHER_WORKSPACE_ID, workspaceToolContext(WORKSPACE_ID)))
                .isInstanceOf(ExecutionException.class)
                .hasMessageContaining("not the workspace " + WORKSPACE_ID);
    }

    private static void assertReportsTheExceptionType(ExecutionException executionException, String failureMessage) {
        Throwable cause = executionException.getCause();

        Class<? extends Throwable> causeClass = cause.getClass();

        assertThat(executionException).hasMessage(failureMessage + ": " + causeClass.getSimpleName());
    }

    private static void assumePolyglotAvailable(String languageId) {
        try (Context context = Context.create()) {
            context.eval(languageId, "1");
        } catch (RuntimeException exception) {
            Assumptions.assumeTrue(
                false, "Polyglot language '" + languageId + "' is not available: " + exception.getMessage());
        }
    }

    private static void authenticate(String authority) {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated(
                "admin@localhost.com", null, List.of(new SimpleGrantedAuthority(authority))));

        SecurityContextHolder.setContext(securityContext);
    }

    private static ToolContext workspaceToolContext(long workspaceId) {
        return new ToolContext(Map.of(AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, workspaceId));
    }

    private long createCodeWorkflow(String name, long workspaceId) {
        Project project = projectCodeWorkflowFacade.createEmptyCodeWorkflow(workspaceId, name, Language.JAVASCRIPT);

        return project.getId();
    }

    private Project getProject(String name, long workspaceId) {
        return projectService.fetchProject(name, workspaceId)
            .orElseThrow();
    }

    private void renameTable(String tableName) {
        switch (tableName) {
            case "code_workflow_container" -> jdbcTemplate.execute(
                "ALTER TABLE code_workflow_container RENAME TO code_workflow_container_unavailable");
            case "project" -> jdbcTemplate.execute("ALTER TABLE project RENAME TO project_unavailable");
            case "project_code_workflow" -> jdbcTemplate.execute(
                "ALTER TABLE project_code_workflow RENAME TO project_code_workflow_unavailable");
            default -> throw new IllegalArgumentException("Unsupported table " + tableName);
        }
    }

    private void restoreTable(String tableName) {
        switch (tableName) {
            case "code_workflow_container" -> jdbcTemplate.execute(
                "ALTER TABLE code_workflow_container_unavailable RENAME TO code_workflow_container");
            case "project" -> jdbcTemplate.execute("ALTER TABLE project_unavailable RENAME TO project");
            case "project_code_workflow" -> jdbcTemplate.execute(
                "ALTER TABLE project_code_workflow_unavailable RENAME TO project_code_workflow");
            default -> throw new IllegalArgumentException("Unsupported table " + tableName);
        }
    }

    private ExecutionException withTableRenamed(String tableName, Runnable runnable) {
        renameTable(tableName);

        try {
            return catchThrowableOfType(ExecutionException.class, runnable::run);
        } finally {
            restoreTable(tableName);
        }
    }

    private static String updateDescription(String source) {
        return source.replace("A code workflow.", "An updated code workflow.");
    }
}
