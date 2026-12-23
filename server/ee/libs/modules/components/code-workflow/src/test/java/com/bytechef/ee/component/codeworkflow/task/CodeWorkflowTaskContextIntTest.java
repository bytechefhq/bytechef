/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.component.codeworkflow.task;

import static com.bytechef.component.definition.ComponentDsl.component;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.automation.project.ProjectHandler;
import com.bytechef.component.ComponentHandler;
import com.bytechef.component.ai.agent.AiAgentComponentHandler;
import com.bytechef.component.ai.agent.spring.SpringAgentComponentHandler;
import com.bytechef.component.ai.llm.facade.AiAgentToolFacade;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.ee.platform.codeworkflow.configuration.domain.CodeWorkflowContainer;
import com.bytechef.ee.platform.codeworkflow.loader.automation.ProjectHandlerLoader;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.evaluator.SpelEvaluator;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.context.ContextFactory;
import com.bytechef.platform.component.definition.ai.agent.ModelFunction;
import com.bytechef.platform.component.service.ActionDefinitionService;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.component.test.config.ComponentTestIntConfiguration;
import com.bytechef.platform.component.visibility.ComponentVisibilityProvider;
import com.bytechef.platform.component.visibility.exception.ComponentDisabledException;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.workflow.definition.TaskDefinition;
import com.bytechef.workflow.definition.TaskDefinition.PerformFunction;
import com.bytechef.workflow.definition.WorkflowDefinition;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.model.tool.DefaultToolCallingManager;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;

/**
 * Runs the code of a workflow with real agents. The model answers with its connection, the system prompt and the text
 * it got.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = {
        ComponentTestIntConfiguration.class,
        CodeWorkflowTaskContextIntTest.CodeWorkflowTaskContextIntTestConfiguration.class
    },
    properties = "bytechef.file-storage.provider=jdbc")
class CodeWorkflowTaskContextIntTest {

    private static final String SOURCE =
        """
            ({
                name: 'test-project',
                workflows: [
                    {
                        name: 'my-workflow',
                        tasks: [
                            {
                                name: 'my-task',
                                perform: (input, context) => {
                                    const outline = context.component.aiAgent.chat(
                                        {messages: [{role: 'system', content: 'planner'}, {role: 'user', content: input.topic}]},
                                        null, {model: {type: 'testModel/v1/model', connection: 'cheap'}});

                                    return context.component.springAgent.run({userPrompt: outline}, null, {
                                        agents: [
                                            {
                                                type: 'springAgent/v1/agent',
                                                name: 'writer',
                                                parameters: {systemPrompt: 'writer', userPrompt: 'Write ' + outline},
                                                clusterElements: {model: {type: 'testModel/v1/model', connection: 'cheap'}}
                                            },
                                            {
                                                type: 'springAgent/v1/agent',
                                                name: 'editor',
                                                parameters: {systemPrompt: 'editor', userPrompt: 'Edit ${writer}'},
                                                clusterElements: {model: {type: 'testModel/v1/model', connection: 'good'}}
                                            }
                                        ]
                                    });
                                }
                            }
                        ]
                    }
                ]
            })
            """;

    private static final Set<String> DISABLED_COMPONENT_NAMES = ConcurrentHashMap.newKeySet();

    @Autowired
    private ActionDefinitionService actionDefinitionService;

    @Autowired
    private CacheManager cacheManager;

    @Autowired
    private ComponentDefinitionService componentDefinitionService;

    @Autowired
    private ContextFactory contextFactory;

    @TempDir
    private Path directory;

    @AfterEach
    void afterEach() {
        DISABLED_COMPONENT_NAMES.clear();
    }

    @Test
    void testATaskCallsAnAiAgentAndASpringAgent() throws Exception {
        assertThat(performTask()).isEqualTo("good editor(Edit cheap writer(Write cheap planner(autumn)))");
    }

    @Test
    void testATaskCannotCallAnAiAgentWithADisabledModel() {
        DISABLED_COMPONENT_NAMES.add("testModel");

        assertThatThrownBy(this::performTask)
            .hasStackTraceContaining(ComponentDisabledException.class.getName())
            .hasMessageContaining(
                "of this step uses the component 'testModel', which is disabled by an administrator.");
    }

    private static ComponentConnection createConnection(long id, String token) {
        return new ComponentConnection("testModel", 1, id, Map.of("token", token), null);
    }

    private Object performTask() throws Exception {
        ActionContext actionContext = contextFactory.createActionContext(
            "codeWorkflow", 1, "perform", 1L, 1L, 1L, 1L, "workflow", null, 0L, PlatformType.AUTOMATION, false);

        CodeWorkflowTaskContext taskContext = new CodeWorkflowTaskContext(
            actionContext, actionDefinitionService,
            Map.of("cheap", createConnection(1, "cheap"), "good", createConnection(2, "good")),
            componentDefinitionService);

        PerformFunction performFunction = loadTask().getPerform();

        return performFunction.apply(Map.of("topic", "autumn"), Map.of(), taskContext);
    }

    private TaskDefinition loadTask() throws IOException {
        Path path = Files.writeString(directory.resolve("project.js"), SOURCE);

        ProjectHandler projectHandler = ProjectHandlerLoader.loadProjectHandler(
            path.toUri()
                .toURL(),
            CodeWorkflowContainer.Language.JAVASCRIPT, "test", cacheManager);

        List<WorkflowDefinition> workflowDefinitions = projectHandler.getWorkflows();

        WorkflowDefinition workflowDefinition = workflowDefinitions.getFirst();

        return (TaskDefinition) workflowDefinition.getTasks()
            .orElseThrow()
            .getFirst();
    }

    private static ChatModel createChatModel(String token) {
        return prompt -> {
            SystemMessage systemMessage = prompt.getSystemMessage();
            List<Message> messages = prompt.getInstructions();

            Message lastMessage = messages.getLast();

            return new ChatResponse(
                List.of(
                    new Generation(
                        new AssistantMessage(
                            "%s %s(%s)".formatted(token, systemMessage.getText(), lastMessage.getText())))));
        };
    }

    @ComponentScan("com.bytechef.component.ai.llm.facade")
    @TestConfiguration
    static class CodeWorkflowTaskContextIntTestConfiguration {

        @Bean("aiAgent_v1_ComponentHandler")
        AiAgentComponentHandler aiAgentComponentHandler(
            AiAgentToolFacade aiAgentToolFacade, ClusterElementDefinitionService clusterElementDefinitionService,
            ToolCallingManager toolCallingManager) {

            return new AiAgentComponentHandler(
                aiAgentToolFacade, clusterElementDefinitionService, toolCallingManager, List.of());
        }

        @Bean
        ComponentVisibilityProvider componentVisibilityProvider() {
            return componentName -> !DISABLED_COMPONENT_NAMES.contains(componentName);
        }

        @Bean
        Evaluator evaluator() {
            return SpelEvaluator.create();
        }

        @Bean("springAgent_v1_ComponentHandler")
        SpringAgentComponentHandler springAgentComponentHandler(
            AiAgentToolFacade aiAgentToolFacade, ClusterElementDefinitionService clusterElementDefinitionService,
            ToolCallingManager toolCallingManager, Evaluator evaluator) {

            return new SpringAgentComponentHandler(
                aiAgentToolFacade, clusterElementDefinitionService, toolCallingManager, List.of(), evaluator);
        }

        @Bean
        ComponentHandler testModelComponentHandler() {
            ComponentDefinition componentDefinition = component("testModel")
                .title("Test Model")
                .clusterElements(
                    ComponentDsl.<ModelFunction>clusterElement("model")
                        .title("Model")
                        .type(ModelFunction.MODEL)
                        .object(
                            () -> (inputParameters, connectionParameters, responseFormatRequired) -> createChatModel(
                                connectionParameters.getRequiredString("token"))));

            return () -> componentDefinition;
        }

        @Bean
        ToolCallingManager toolCallingManager() {
            return DefaultToolCallingManager.builder()
                .build();
        }
    }
}
