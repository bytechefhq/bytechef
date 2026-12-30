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

package com.bytechef.component.script;

import static com.bytechef.component.definition.ComponentDsl.component;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.atlas.worker.task.handler.TaskHandler;
import com.bytechef.component.ComponentHandler;
import com.bytechef.component.ai.agent.AiAgentComponentHandler;
import com.bytechef.component.ai.llm.facade.AiAgentToolFacade;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.script.task.handler.ScriptJavaScriptTaskHandler;
import com.bytechef.component.script.task.handler.ScriptPythonTaskHandler;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.evaluator.SpelEvaluator;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ai.agent.ModelFunction;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.test.ComponentJobTestExecutor;
import com.bytechef.platform.component.test.config.ComponentTestIntConfiguration;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.graalvm.polyglot.Context;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.model.tool.DefaultToolCallingManager;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = {
        ComponentTestIntConfiguration.class,
        ScriptComponentHandlerIntTest.ScriptComponentHandlerIntTestConfiguration.class
    },
    properties = {
        "bytechef.workflow.repository.classpath.enabled=true",
        "bytechef.script.runners.graalvm.enabled=true"
    })
public class ScriptComponentHandlerIntTest {

    private static final Base64.Encoder ENCODER = Base64.getEncoder();

    @BeforeAll
    static void warmUpPolyglotLanguages() {
        for (String languageId : List.of("js", "python")) {
            try (Context context = Context.create()) {
                context.eval(languageId, "1");
            } catch (RuntimeException exception) {
                continue;
            }
        }
    }

    private final TaskHandler<Object> taskHandler = taskExecution -> {
        Map<String, ?> parameters = taskExecution.getParameters();

        return parameters.get("value");
    };

    @Autowired
    private ComponentJobTestExecutor componentJobTestExecutor;

    @Autowired
    private ConnectionService connectionService;

    @Autowired
    private ScriptPythonTaskHandler scriptPythonTaskHandler;

    @Autowired
    private ScriptJavaScriptTaskHandler scriptJavaScriptTaskHandler;

    @Autowired
    private TaskFileStorage taskFileStorage;

    @Disabled
    @Test
    public void testPerformJava() {
        // TODO
    }

    @Test
    @Timeout(120)
    public void testPerformJavaScript() {
        Job job = componentJobTestExecutor.execute(
            ENCODER.encodeToString("script_v1_javascript".getBytes(StandardCharsets.UTF_8)),
            Map.of("factor", 3),
            Map.of("var/v1/set", taskHandler, "script/v1/javascript", scriptJavaScriptTaskHandler));

        assertThat(job.getStatus()).isEqualTo(Job.Status.COMPLETED);

        Map<String, ?> outputs = taskFileStorage.readJobOutputs(job.getOutputs());

        Assertions.assertEquals(6000, outputs.get("result"));
    }

    @Test
    @Timeout(120)
    public void testPerformJavaScriptCallsAiAgent() {
        Connection connection = new Connection();

        connection.setComponentName("testModel");
        connection.setConnectionVersion(1);
        connection.setId(1L);
        connection.setParameters(Map.of());

        when(connectionService.getConnection(1L)).thenReturn(connection);

        TaskHandler<?> connectedTaskHandler = taskExecution -> {
            taskExecution.putMetadata(MetadataConstants.CONNECTION_IDS, Map.of("testModel", 1L));

            return scriptJavaScriptTaskHandler.handle(taskExecution);
        };

        Job job = componentJobTestExecutor.execute(
            ENCODER.encodeToString("script_v1_javascript_ai_agent".getBytes(StandardCharsets.UTF_8)), Map.of(),
            Map.of("script/v1/javascript", connectedTaskHandler));

        assertThat(job.getStatus()).isEqualTo(Job.Status.COMPLETED);

        Map<String, ?> outputs = taskFileStorage.readJobOutputs(job.getOutputs());

        assertThat(outputs.get("result")).isEqualTo("editor(Edit planner(autumn))");
    }

    @Test
    @Timeout(120)
    public void testPerformPython() {
        Job job = componentJobTestExecutor.execute(
            ENCODER.encodeToString("script_v1_python".getBytes(StandardCharsets.UTF_8)),
            Map.of("factor", 3),
            Map.of("var/v1/set", taskHandler, "script/v1/python", scriptPythonTaskHandler));

        assertThat(job.getStatus()).isEqualTo(Job.Status.COMPLETED);

        Map<String, ?> outputs = taskFileStorage.readJobOutputs(job.getOutputs());

        Assertions.assertEquals(6000, outputs.get("result"));
    }

    private static ChatModel createChatModel() {
        return prompt -> {
            SystemMessage systemMessage = prompt.getSystemMessage();
            UserMessage userMessage = prompt.getUserMessage();

            return new ChatResponse(
                List.of(
                    new Generation(
                        new AssistantMessage("%s(%s)".formatted(systemMessage.getText(), userMessage.getText())))));
        };
    }

    @ComponentScan(basePackages = {
        "com.bytechef.component.ai.llm.facade", "com.bytechef.component.script"
    })
    @TestConfiguration
    public static class ScriptComponentHandlerIntTestConfiguration {

        @Bean("aiAgent_v1_ComponentHandler")
        AiAgentComponentHandler aiAgentComponentHandler(
            AiAgentToolFacade aiAgentToolFacade, ClusterElementDefinitionService clusterElementDefinitionService,
            ToolCallingManager toolCallingManager) {

            return new AiAgentComponentHandler(
                aiAgentToolFacade, clusterElementDefinitionService, _ -> toolCallingManager, List.of(), List.of(),
                List.of());
        }

        @Bean
        Evaluator evaluator() {
            return SpelEvaluator.create();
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
                            () -> (
                                inputParameters, connectionParameters, responseFormatRequired) -> createChatModel()));

            return () -> componentDefinition;
        }

        @Bean
        ToolCallingManager toolCallingManager() {
            return DefaultToolCallingManager.builder()
                .build();
        }
    }
}
