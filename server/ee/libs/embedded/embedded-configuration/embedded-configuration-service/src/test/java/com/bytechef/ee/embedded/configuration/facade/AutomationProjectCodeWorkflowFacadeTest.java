/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectVersion;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.project.definition.ProjectDefinition;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.configuration.domain.ProjectCodeWorkflow;
import com.bytechef.ee.automation.configuration.facade.ProjectCodeWorkflowDraftFacade;
import com.bytechef.ee.automation.configuration.service.ProjectCodeWorkflowService;
import com.bytechef.ee.embedded.configuration.dto.AutomationProjectCodeWorkflowSourceDTO;
import com.bytechef.ee.embedded.configuration.dto.AutomationProjectCodeWorkflowStateDTO;
import com.bytechef.ee.embedded.configuration.dto.AutomationProjectDTO;
import com.bytechef.ee.embedded.configuration.exception.CodeWorkflowErrorType;
import com.bytechef.ee.platform.codeworkflow.configuration.domain.CodeWorkflowContainer;
import com.bytechef.ee.platform.codeworkflow.configuration.domain.CodeWorkflowContainer.Language;
import com.bytechef.ee.platform.codeworkflow.configuration.service.CodeWorkflowContainerService;
import com.bytechef.ee.platform.codeworkflow.file.storage.CodeWorkflowFileStorage;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.constant.AuthorityConstants;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.assertj.core.api.ThrowableAssert;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cache.CacheManager;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(MockitoExtension.class)
class AutomationProjectCodeWorkflowFacadeTest {

    @Mock
    private AutomationProjectConfigurationFacade automationProjectConfigurationFacade;

    @Mock
    private AutomationProjectFacade automationProjectFacade;

    @Mock
    private CodeWorkflowContainerService codeWorkflowContainerService;

    @Mock
    private CodeWorkflowFileStorage codeWorkflowFileStorage;

    @Mock
    private ProjectCodeWorkflowDraftFacade projectCodeWorkflowDraftFacade;

    @Mock
    private ProjectCodeWorkflowService projectCodeWorkflowService;

    @Mock
    private ProjectService projectService;

    @Test
    void testSaveWritesTheDraftThenPublishesThroughTheCatalog() {
        when(automationProjectFacade.fetchProjectIdByName("my-project")).thenReturn(Optional.of(7L));

        Project project = new Project();

        project.setId(7L);

        when(projectService.getProject(7L)).thenReturn(project);

        List<String> warnings =
            facade().save(jsProject("my-project"), Language.JAVASCRIPT, Environment.PRODUCTION, false);

        InOrder inOrder = inOrder(projectCodeWorkflowDraftFacade, automationProjectFacade);

        inOrder.verify(projectCodeWorkflowDraftFacade)
            .saveDraft(eq(project), any(ProjectDefinition.class), any(), eq(Language.JAVASCRIPT));
        inOrder.verify(automationProjectFacade)
            .publishProject(7L, null);

        assertThat(warnings).isNotEmpty();
    }

    @Test
    void testFirstDeployCreatesTheCatalogProject() {
        when(automationProjectFacade.fetchProjectIdByName("acme-billing")).thenReturn(Optional.empty());
        when(automationProjectFacade.createProject(
            eq("acme-billing"), any(), isNull(), eq(List.of()), isNull())).thenReturn(100L);

        Project project = new Project();

        project.setId(100L);

        when(projectService.getProject(100L)).thenReturn(project);

        facade().save(jsProject("acme-billing"), Language.JAVASCRIPT, Environment.PRODUCTION, false);

        verify(projectCodeWorkflowDraftFacade)
            .saveDraft(eq(project), any(ProjectDefinition.class), any(), eq(Language.JAVASCRIPT));
        verify(automationProjectFacade).publishProject(100L, null);
        verify(projectService, never()).publishProject(anyLong(), any(), anyBoolean());
    }

    @Test
    void testSaveReturnsWarningForWorkflowWithNoTrigger() {
        List<String> warnings = saveWithTriggers("");

        assertThat(warnings).hasSize(1);
        assertThat(warnings.getFirst()).contains("has no trigger that can start it");
    }

    @Test
    void testSaveReturnsWarningForWorkflowWithOnlyManualTrigger() {
        List<String> warnings = saveWithTriggers("{name: 'manual', type: 'manual/v1/manual'}");

        assertThat(warnings).hasSize(1);
        assertThat(warnings.getFirst()).contains("has no trigger that can start it");
    }

    @Test
    void testSaveReturnsNoWarningForWorkflowWithPollingTrigger() {
        assertThat(saveWithTriggers("{name: 'newEmail', type: 'googleMail/v1/newEmailPolling'}")).isEmpty();
    }

    @Test
    void testSaveReturnsNoWarningForWorkflowWithRequestTrigger() {
        assertThat(saveWithTriggers("{name: 'request', type: 'request/v1/request'}")).isEmpty();
    }

    @Test
    void testCreateEmptyCodeWorkflowCreatesAnUnpublishedCatalogDraft() {
        when(automationProjectFacade.fetchProjectIdByName("orders")).thenReturn(Optional.empty());
        when(automationProjectFacade.createProject(
            eq("orders"), any(), eq("Sales"), eq(List.of("crm")), eq("true"))).thenReturn(7L);

        Project project = new Project();

        project.setId(7L);

        when(projectService.getProject(7L)).thenReturn(project);

        long id = facade().createEmptyCodeWorkflow(
            "orders", Language.JAVASCRIPT, null, "Sales", List.of("crm"), "true");

        assertThat(id).isEqualTo(7L);

        verify(projectCodeWorkflowDraftFacade)
            .saveDraft(eq(project), any(ProjectDefinition.class), any(), eq(Language.JAVASCRIPT));
        verify(automationProjectFacade, never()).publishProject(anyLong(), any());
    }

    @Test
    void testCreateEmptyCodeWorkflowRejectsAnExistingName() {
        when(automationProjectFacade.fetchProjectIdByName("orders")).thenReturn(Optional.of(7L));

        assertErrorKey(
            () -> facade().createEmptyCodeWorkflow("orders", Language.JAVASCRIPT, null, null, null, null),
            CodeWorkflowErrorType.CODE_WORKFLOW_ALREADY_EXISTS);
    }

    @Test
    void testCreateEmptyCodeWorkflowRejectsTheReservedPrefix() {
        assertErrorKey(
            () -> facade().createEmptyCodeWorkflow(
                "__EMBEDDED_AUTOMATION__x", Language.JAVASCRIPT, null, null, null, null),
            CodeWorkflowErrorType.INVALID_CODE_WORKFLOW_NAME);
    }

    @Test
    void testCreateEmptyCodeWorkflowRejectsJava() {
        assertErrorKey(
            () -> facade().createEmptyCodeWorkflow("orders", Language.JAVA, null, null, null, null),
            CodeWorkflowErrorType.LANGUAGE_NOT_SUPPORTED);
    }

    @Test
    void testUpdateCodeWorkflowSourceSavesADraftWithoutPublishing() {
        stubCatalogCodeProject(7L, "orders", Language.JAVASCRIPT);

        facade().updateCodeWorkflowSource(7L, jsSource("orders"));

        verify(projectCodeWorkflowDraftFacade)
            .saveDraft(any(Project.class), any(ProjectDefinition.class), any(), eq(Language.JAVASCRIPT));
        verify(automationProjectFacade, never()).publishProject(anyLong(), any());
    }

    @Test
    void testUpdateCodeWorkflowSourceWithANewNameRenamesTheProject() {
        stubCatalogCodeProject(7L, "orders", Language.JAVASCRIPT);

        when(automationProjectFacade.fetchProjectIdByName("renamed")).thenReturn(Optional.empty());
        when(projectService.update(any(Project.class))).thenAnswer(invocation -> invocation.getArgument(0));

        facade().updateCodeWorkflowSource(7L, jsSource("renamed"));

        ArgumentCaptor<Project> projectCaptor = ArgumentCaptor.forClass(Project.class);

        verify(projectService).update(projectCaptor.capture());

        Project renamedProject = projectCaptor.getValue();

        assertThat(renamedProject.getName()).isEqualTo("renamed");

        verify(projectCodeWorkflowDraftFacade)
            .saveDraft(eq(renamedProject), any(ProjectDefinition.class), any(), eq(Language.JAVASCRIPT));
    }

    @Test
    void testUpdateCodeWorkflowSourceRejectsTheNameOfAnotherCatalogProject() {
        stubCatalogCodeProject(7L, "orders", Language.JAVASCRIPT);

        when(automationProjectFacade.fetchProjectIdByName("invoices")).thenReturn(Optional.of(8L));

        assertErrorKey(
            () -> facade().updateCodeWorkflowSource(7L, jsSource("invoices")),
            CodeWorkflowErrorType.CODE_WORKFLOW_ALREADY_EXISTS);

        verify(projectService, never()).update(any(Project.class));
        verify(projectCodeWorkflowDraftFacade, never()).saveDraft(any(), any(), any(), any());
    }

    @Test
    void testUpdateCodeWorkflowSourceRejectsAnUnloadableSource() {
        stubCatalogCodeProject(7L, "orders", Language.JAVASCRIPT);

        assertErrorKey(
            () -> facade().updateCodeWorkflowSource(7L, "this is not javascript ("),
            CodeWorkflowErrorType.SOURCE_LOAD_FAILED);
    }

    @Test
    void testSaveRejectsAnUnloadableSource() {
        byte[] source = "export default ({name: \"x\", version: \"1\", workflows: []})".getBytes(
            StandardCharsets.UTF_8);

        assertErrorKey(
            () -> facade().save(source, Language.JAVASCRIPT, Environment.PRODUCTION, false),
            CodeWorkflowErrorType.SOURCE_LOAD_FAILED);

        verify(automationProjectFacade, never()).publishProject(anyLong(), any());
    }

    @Test
    void testCodeWorkflowSourceOfAVisualCatalogProjectFailsCleanly() {
        when(automationProjectFacade.getProject(8L)).thenReturn(mock(AutomationProjectDTO.class));
        when(projectCodeWorkflowService.fetchProjectCodeWorkflow(8L)).thenReturn(Optional.empty());

        assertErrorKey(
            () -> facade().getCodeWorkflowSource(8L), CodeWorkflowErrorType.LANGUAGE_NOT_SUPPORTED);
        assertErrorKey(
            () -> facade().updateCodeWorkflowSource(8L, jsSource("x")), CodeWorkflowErrorType.LANGUAGE_NOT_SUPPORTED);
    }

    @Test
    void testGetCodeWorkflowSourceReturnsContentAndLanguage() {
        stubCatalogCodeProject(7L, "orders", Language.PYTHON);

        when(codeWorkflowFileStorage.readCodeWorkflowFileContent(any())).thenReturn("source");

        assertThat(facade().getCodeWorkflowSource(7L))
            .isEqualTo(new AutomationProjectCodeWorkflowSourceDTO("source", Language.PYTHON));
    }

    @Test
    void testGetCodeWorkflowStateIsPublishableWhenTheDraftHasItsOwnSource() {
        stubCatalogCodeProject(7L, "orders", Language.PYTHON, 3, 3);

        assertThat(facade().getCodeWorkflowState(7L))
            .contains(new AutomationProjectCodeWorkflowStateDTO(Language.PYTHON, true));
    }

    @Test
    void testGetCodeWorkflowStateIsNotPublishableWhenTheDraftHasNoSourceOfItsOwn() {
        stubCatalogCodeProject(7L, "orders", Language.JAVASCRIPT, 2, 3);

        assertThat(facade().getCodeWorkflowState(7L))
            .contains(new AutomationProjectCodeWorkflowStateDTO(Language.JAVASCRIPT, false));
    }

    @Test
    void testGetCodeWorkflowStateIsEmptyForAVisualProject() {
        Project project = new Project();

        project.setId(8L);
        project.setProjectVersions(List.of(new ProjectVersion(1)));

        when(projectService.getProject(8L)).thenReturn(project);
        when(projectCodeWorkflowService.fetchProjectCodeWorkflow(8L)).thenReturn(Optional.empty());

        assertThat(facade().getCodeWorkflowState(8L)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "createEmptyCodeWorkflow", "getCodeWorkflowSource", "getCodeWorkflowState", "getPublishedProjects",
        "updateCodeWorkflowSource", "save"
    })
    void testCodeWorkflowMethodsAreAdminOnly(String methodName) {
        Method method = Arrays.stream(AutomationProjectCodeWorkflowFacadeImpl.class.getDeclaredMethods())
            .filter(declaredMethod -> declaredMethod.getName()
                .equals(methodName))
            .findFirst()
            .orElseThrow();

        assertThat(method.getAnnotation(PreAuthorize.class))
            .extracting(PreAuthorize::value)
            .isEqualTo("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")");
    }

    private void stubCatalogCodeProject(long projectId, String displayName, Language language) {
        stubCatalogCodeProject(projectId, displayName, language, null, 1);
    }

    private void stubCatalogCodeProject(
        long projectId, String displayName, Language language, Integer codeRowVersion, int draftVersion) {

        lenient().when(automationProjectFacade.getProject(projectId))
            .thenReturn(mock(AutomationProjectDTO.class));

        Project project = new Project();

        project.setId(projectId);
        project.setName(displayName);
        project.setProjectVersions(List.of(new ProjectVersion(draftVersion)));

        lenient().when(projectService.getProject(projectId))
            .thenReturn(project);

        ProjectCodeWorkflow projectCodeWorkflow = mock(ProjectCodeWorkflow.class);

        when(projectCodeWorkflow.getCodeWorkflowContainerId()).thenReturn(50L);

        if (codeRowVersion != null) {
            when(projectCodeWorkflow.getProjectVersion()).thenReturn(codeRowVersion);
        }

        when(projectCodeWorkflowService.fetchProjectCodeWorkflow(projectId))
            .thenReturn(Optional.of(projectCodeWorkflow));

        CodeWorkflowContainer codeWorkflowContainer = mock(CodeWorkflowContainer.class);

        when(codeWorkflowContainer.getLanguage()).thenReturn(language);
        when(codeWorkflowContainerService.getCodeWorkflowContainer(50L)).thenReturn(codeWorkflowContainer);
    }

    private static void assertErrorKey(ThrowableAssert.ThrowingCallable callable, CodeWorkflowErrorType errorType) {
        assertThatThrownBy(callable)
            .isInstanceOf(ConfigurationException.class)
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(errorType.getErrorKey()));
    }

    private static String jsSource(String name) {
        return "({name: \"" + name + "\", version: \"1\", workflows: [{name: \"my-workflow\", "
            + "label: \"My Workflow\", tasks: [{name: \"my-task\", label: \"My Task\", "
            + "perform: function() { return \"hello\"; }}]}]})";
    }

    private AutomationProjectCodeWorkflowFacadeImpl facade() {
        return new AutomationProjectCodeWorkflowFacadeImpl(
            new ApplicationProperties(), automationProjectConfigurationFacade,
            automationProjectFacade, mock(CacheManager.class),
            codeWorkflowContainerService, codeWorkflowFileStorage, projectCodeWorkflowDraftFacade,
            projectCodeWorkflowService, projectService);
    }

    private List<String> saveWithTriggers(String triggers) {
        when(automationProjectFacade.fetchProjectIdByName("acme-billing")).thenReturn(Optional.of(100L));

        Project project = new Project();

        project.setId(100L);

        when(projectService.getProject(100L)).thenReturn(project);

        return facade().save(jsProject("acme-billing", triggers), Language.JAVASCRIPT, Environment.PRODUCTION, false);
    }

    private static byte[] jsProject(String name) {
        return jsProject(name, "");
    }

    @SuppressFBWarnings("VA_FORMAT_STRING_USES_NEWLINE")
    private static byte[] jsProject(String name, String triggers) {
        String source = """
            ({
                name: "%s",
                version: "1",
                description: "A code workflow.",
                workflows: [
                    {
                        name: "charge",
                        label: "Charge",
                        triggers: [%s],
                        tasks: [
                            {
                                name: "my-task",
                                label: "My Task",
                                perform: function () {
                                    return "hello";
                                }
                            }
                        ]
                    }
                ]
            })
            """.formatted(name, triggers);

        return source.getBytes(StandardCharsets.UTF_8);
    }
}
