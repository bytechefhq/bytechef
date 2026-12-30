/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.component.codeworkflow.task;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.project.ProjectHandler;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.embedded.codeworkflow.loader.IntegrationHandlerLoader;
import com.bytechef.ee.platform.codeworkflow.configuration.domain.CodeWorkflowContainer;
import com.bytechef.ee.platform.codeworkflow.configuration.domain.CodeWorkflowContainer.Language;
import com.bytechef.ee.platform.codeworkflow.configuration.service.CodeWorkflowContainerService;
import com.bytechef.ee.platform.codeworkflow.file.storage.CodeWorkflowFileStorage;
import com.bytechef.ee.platform.codeworkflow.loader.automation.ProjectHandlerLoader;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ActionDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.MockedStatic;
import org.springframework.cache.CacheManager;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class CodeWorkflowTaskExecutorTest {

    private static final String AUTOMATION_JAVASCRIPT_SOURCE = """
        ({
            name: 'test-project',
            workflows: [
                {
                    name: 'my-workflow',
                    tasks: [
                        {
                            name: 'my-task',
                            perform: () => 'automation result'
                        }
                    ]
                }
            ]
        })
        """;

    private static final String EMBEDDED_JAVASCRIPT_SOURCE = """
        ({
            componentName: 'test-component',
            componentVersion: 1,
            workflows: [
                {
                    name: 'my-workflow',
                    tasks: [
                        {
                            name: 'my-task',
                            perform: () => 'embedded result'
                        }
                    ]
                }
            ]
        })
        """;

    @TempDir
    private Path tempDir;

    private final ActionDefinitionService actionDefinitionService = mock(ActionDefinitionService.class);
    private final ComponentDefinitionService componentDefinitionService = mock(ComponentDefinitionService.class);

    @Test
    void testExecutePerformResolvesATaskNestedInAGroup() throws Exception {
        String source = """
            ({
                name: 'test-project',
                workflows: [
                    {
                        name: 'my-workflow',
                        tasks: [
                            {
                                name: 'notify',
                                type: 'parallel',
                                tasks: [{name: 'slack', perform: () => 'posted'}]
                            }
                        ]
                    }
                ]
            })
            """;

        CodeWorkflowTaskExecutor codeWorkflowTaskExecutor = createExecutor("grouped.js", source);

        Object result = codeWorkflowTaskExecutor.executePerform(
            "code-workflow-container-uuid", "my-workflow", "slack", PlatformType.AUTOMATION,
            ParametersFactory.create(Map.of()), Map.of(), mock(ActionContext.class));

        assertEquals("posted", result);
    }

    @Test
    void testExecutePerformForAutomation() throws Exception {
        CodeWorkflowTaskExecutor codeWorkflowTaskExecutor = createExecutor(
            "automation.js", AUTOMATION_JAVASCRIPT_SOURCE);

        Object result = codeWorkflowTaskExecutor.executePerform(
            "code-workflow-container-uuid", "my-workflow", "my-task", PlatformType.AUTOMATION,
            ParametersFactory.create(Map.of()), Map.of(), mock(ActionContext.class));

        assertEquals("automation result", result);
    }

    @Test
    void testExecutePerformForEmbedded() throws Exception {
        CodeWorkflowTaskExecutor codeWorkflowTaskExecutor = createExecutor(
            "integration.js", EMBEDDED_JAVASCRIPT_SOURCE);

        Object result = codeWorkflowTaskExecutor.executePerform(
            "code-workflow-container-uuid", "my-workflow", "my-task", PlatformType.EMBEDDED,
            ParametersFactory.create(Map.of()), Map.of(), mock(ActionContext.class));

        assertEquals("embedded result", result);
    }

    @Test
    void testExecutePerformThreadsTaskContextToScriptTask() throws Exception {
        String contextJavaScriptSource = """
            ({
                name: 'test-project',
                workflows: [
                    {
                        name: 'my-workflow',
                        tasks: [
                            {
                                name: 'my-task',
                                perform: (input, context) => context.component.component1.action1({x: 1}, 'connection1')
                            }
                        ]
                    }
                ]
            })
            """;

        CodeWorkflowTaskExecutor codeWorkflowTaskExecutor = createExecutor(
            "automation-context.js", contextJavaScriptSource);

        ComponentConnection componentConnection = new ComponentConnection("component1", 1, 1L, Map.of(), null);

        ActionContext actionContext = mock(ActionContext.class);

        when(componentDefinitionService.getComponentDefinition("component1", null))
            .thenReturn(new ComponentDefinition("component1"));
        when(
            actionDefinitionService.executePerformForPolyglot(
                eq("component1"), eq(0), eq("action1"), eq(Map.of("x", 1)), eq(componentConnection), any(), any(),
                isNull(), eq(actionContext)))
                    .thenReturn("component result");

        Object result = codeWorkflowTaskExecutor.executePerform(
            "code-workflow-container-uuid", "my-workflow", "my-task", PlatformType.AUTOMATION,
            ParametersFactory.create(Map.of()), Map.of("connection1", componentConnection), actionContext);

        assertEquals("component result", result);
    }

    @Test
    void testExecutePerformPassesInputAndDeclaredConnectionsToAThreeArgumentPerform() throws Exception {
        String source = """
            ({
                name: 'test-project',
                workflows: [
                    {
                        name: 'my-workflow',
                        tasks: [
                            {
                                name: 'my-task',
                                perform: (input, connection, context) =>
                                    input.orderId + ':' + connection.crm.token + ':' + typeof context.component
                            }
                        ]
                    }
                ]
            })
            """;

        CodeWorkflowTaskExecutor codeWorkflowTaskExecutor = createExecutor("three-arguments.js", source);

        ComponentConnection componentConnection = new ComponentConnection(
            "crmComponent", 1, 1L, Map.of("token", "secret"), null);

        Object result = codeWorkflowTaskExecutor.executePerform(
            "code-workflow-container-uuid", "my-workflow", "my-task", PlatformType.AUTOMATION,
            ParametersFactory.create(Map.of("input", Map.of("orderId", "42"))), Map.of("crm", componentConnection),
            mock(ActionContext.class));

        assertEquals("42:secret:object", result);
    }

    @Test
    void testExecutePerformPassesInputToATwoArgumentPerform() throws Exception {
        String source = """
            ({
                name: 'test-project',
                workflows: [
                    {
                        name: 'my-workflow',
                        tasks: [
                            {
                                name: 'my-task',
                                perform: (input, context) => input.orderId + ':' + typeof context.log
                            }
                        ]
                    }
                ]
            })
            """;

        CodeWorkflowTaskExecutor codeWorkflowTaskExecutor = createExecutor("two-arguments.js", source);

        Object result = codeWorkflowTaskExecutor.executePerform(
            "code-workflow-container-uuid", "my-workflow", "my-task", PlatformType.AUTOMATION,
            ParametersFactory.create(Map.of("input", Map.of("orderId", "42"))), Map.of(), mock(ActionContext.class));

        assertEquals("42:function", result);
    }

    @Test
    void testCreateTaskContextThreadsComponentConnectionsAndActionContext() throws Exception {
        CodeWorkflowTaskExecutor codeWorkflowTaskExecutor = createExecutor(
            "automation.js", AUTOMATION_JAVASCRIPT_SOURCE);

        ComponentConnection componentConnection = new ComponentConnection("component1", 1, 1L, Map.of(), null);

        Map<String, ComponentConnection> componentConnections = Map.of("connection1", componentConnection);

        ActionContext actionContext = mock(ActionContext.class);

        when(componentDefinitionService.getComponentDefinition("component1", null))
            .thenReturn(new ComponentDefinition("component1"));

        CodeWorkflowTaskContext taskContext =
            codeWorkflowTaskExecutor.createTaskContext(componentConnections, actionContext);

        taskContext.component("component1", "action1", Map.of(), "connection1");

        verify(actionDefinitionService).executePerformForPolyglot(
            eq("component1"), eq(0), eq("action1"), eq(Map.of()), eq(componentConnection), any(), any(), isNull(),
            eq(actionContext));
    }

    @ParameterizedTest
    @EnumSource(PlatformType.class)
    void testExecutePerformRejectsStoredJavaCodeWorkflowWhenJavaDisabled(PlatformType platformType) {
        CodeWorkflowFileStorage codeWorkflowFileStorage = mock(CodeWorkflowFileStorage.class);

        CodeWorkflowTaskExecutor codeWorkflowTaskExecutor = createJavaExecutor(false, codeWorkflowFileStorage);

        try (MockedStatic<ProjectHandlerLoader> projectHandlerLoader = mockStatic(ProjectHandlerLoader.class);
            MockedStatic<IntegrationHandlerLoader> integrationHandlerLoader = mockStatic(
                IntegrationHandlerLoader.class)) {

            assertThatThrownBy(
                () -> codeWorkflowTaskExecutor.executePerform(
                    "code-workflow-container-uuid", "my-workflow", "my-task", platformType,
                    ParametersFactory.create(Map.of()), Map.of(), mock(ActionContext.class)))
                        .isInstanceOf(IllegalStateException.class)
                        .hasMessageContaining("bytechef.workflow.code-workflow.java.enabled");

            projectHandlerLoader.verifyNoInteractions();
            integrationHandlerLoader.verifyNoInteractions();
        }

        verifyNoInteractions(codeWorkflowFileStorage);
    }

    @Test
    void testExecutePerformLoadsStoredJavaCodeWorkflowWhenJavaEnabled() {
        CodeWorkflowTaskExecutor codeWorkflowTaskExecutor = createJavaExecutor(
            true, mock(CodeWorkflowFileStorage.class));

        ProjectHandler projectHandler = mock(ProjectHandler.class);

        when(projectHandler.getWorkflows()).thenReturn(List.of());

        try (MockedStatic<ProjectHandlerLoader> projectHandlerLoader = mockStatic(ProjectHandlerLoader.class)) {
            projectHandlerLoader
                .when(() -> ProjectHandlerLoader.loadProjectHandler(any(), eq(Language.JAVA), any(), any()))
                .thenReturn(projectHandler);

            assertThatThrownBy(
                () -> codeWorkflowTaskExecutor.executePerform(
                    "code-workflow-container-uuid", "my-workflow", "my-task", PlatformType.AUTOMATION,
                    ParametersFactory.create(Map.of()), Map.of(), mock(ActionContext.class)))
                        .hasMessage("Workflow not found");
        }
    }

    private CodeWorkflowTaskExecutor createJavaExecutor(
        boolean javaEnabled, CodeWorkflowFileStorage codeWorkflowFileStorage) {

        CodeWorkflowContainer codeWorkflowContainer = mock(CodeWorkflowContainer.class);

        when(codeWorkflowContainer.getLanguage()).thenReturn(Language.JAVA);

        CodeWorkflowContainerService codeWorkflowContainerService = mock(CodeWorkflowContainerService.class);

        when(codeWorkflowContainerService.getCodeWorkflowContainer(anyString())).thenReturn(codeWorkflowContainer);

        return new CodeWorkflowTaskExecutor(
            actionDefinitionService, applicationProperties(javaEnabled), mock(CacheManager.class),
            codeWorkflowContainerService, codeWorkflowFileStorage, componentDefinitionService);
    }

    private static ApplicationProperties applicationProperties(boolean javaEnabled) {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.Workflow workflow = applicationProperties.getWorkflow();

        ApplicationProperties.Workflow.CodeWorkflow codeWorkflow = workflow.getCodeWorkflow();

        ApplicationProperties.Workflow.CodeWorkflow.Java java = codeWorkflow.getJava();

        java.setEnabled(javaEnabled);

        return applicationProperties;
    }

    private CodeWorkflowTaskExecutor createExecutor(String scriptFileName, String scriptSource) throws IOException {
        Path scriptPath = tempDir.resolve(scriptFileName);

        Files.writeString(scriptPath, scriptSource);

        CodeWorkflowContainer codeWorkflowContainer = mock(CodeWorkflowContainer.class);

        when(codeWorkflowContainer.getLanguage()).thenReturn(Language.JAVASCRIPT);

        CodeWorkflowContainerService codeWorkflowContainerService = mock(CodeWorkflowContainerService.class);

        when(codeWorkflowContainerService.getCodeWorkflowContainer(anyString())).thenReturn(codeWorkflowContainer);

        CodeWorkflowFileStorage codeWorkflowFileStorage = mock(CodeWorkflowFileStorage.class);

        URI scriptUri = scriptPath.toUri();

        when(codeWorkflowFileStorage.getCodeWorkflowFileURL(any())).thenReturn(scriptUri.toURL());

        return new CodeWorkflowTaskExecutor(
            actionDefinitionService, applicationProperties(false), mock(CacheManager.class),
            codeWorkflowContainerService, codeWorkflowFileStorage, componentDefinitionService);
    }
}
