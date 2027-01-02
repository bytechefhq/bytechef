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

import static com.bytechef.component.definition.ComponentDsl.action;
import static com.bytechef.component.definition.ComponentDsl.component;
import static com.bytechef.component.definition.ComponentDsl.string;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.atlas.worker.task.handler.TaskHandler;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.component.ComponentHandler;
import com.bytechef.component.ai.agent.AiAgentComponentHandler;
import com.bytechef.component.ai.llm.facade.AiAgentToolFacade;
import com.bytechef.component.ai.llm.tool.ClusterElementToolCallbacks;
import com.bytechef.component.approval.ApprovalComponentHandler;
import com.bytechef.component.datastream.action.DataStreamStreamAction;
import com.bytechef.component.datastream.action.definition.DataStreamStreamActionDefinition;
import com.bytechef.component.datastream.batch.InMemoryBatchJobFactory;
import com.bytechef.component.datastream.listener.DataStreamJobExecutionListener;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.Property;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.component.definition.datastream.ItemReader;
import com.bytechef.component.definition.datastream.ItemWriter;
import com.bytechef.component.script.cluster.datastream.ScriptJavaScriptItemProcessor;
import com.bytechef.component.script.cluster.datastream.ScriptPythonItemProcessor;
import com.bytechef.component.script.cluster.datastream.definition.ScriptClusterElementDefinition;
import com.bytechef.component.script.task.handler.ScriptJavaScriptTaskHandler;
import com.bytechef.component.script.task.handler.ScriptPythonTaskHandler;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.evaluator.SpelEvaluator;
import com.bytechef.platform.ai.tool.FromAi;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.context.ContextFactory;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.JobContextAware;
import com.bytechef.platform.component.definition.MultipleConnectionsPerformFunction;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.definition.ai.agent.ModelFunction;
import com.bytechef.platform.component.definition.datastream.ItemProcessor;
import com.bytechef.platform.component.polyglot.ScriptSandboxMode;
import com.bytechef.platform.component.runner.PolyglotEngine;
import com.bytechef.platform.component.runner.ScriptCaller;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.test.ComponentJobTestExecutor;
import com.bytechef.platform.component.test.config.ComponentTestIntConfiguration;
import com.bytechef.platform.component.visibility.ComponentVisibilityProvider;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;
import org.graalvm.polyglot.Context;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.DefaultToolCallingManager;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.batch.core.launch.JobLauncher;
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
        "bytechef.public-url=https://example.com",
        "bytechef.workflow.repository.classpath.enabled=true",
        "bytechef.script.runners.graalvm.enabled=true"
    })
public class ScriptComponentHandlerIntTest {

    private static final Base64.Encoder ENCODER = Base64.getEncoder();
    private static final List<String> READ_FILES = new CopyOnWriteArrayList<>();
    private static final List<String> SENT_FORM_URLS = new CopyOnWriteArrayList<>();
    private static final List<Map<String, Object>> WRITTEN_ITEMS = new CopyOnWriteArrayList<>();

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
    private AiAgentToolFacade aiAgentToolFacade;

    @Autowired
    private ClusterElementDefinitionService clusterElementDefinitionService;

    @Autowired
    private ComponentJobTestExecutor componentJobTestExecutor;

    @Autowired
    private ConnectionService connectionService;

    @Autowired
    private ContextFactory contextFactory;

    @Autowired
    private PolyglotEngine polyglotEngine;

    @Autowired
    private ScriptPythonTaskHandler scriptPythonTaskHandler;

    @Autowired
    private ScriptJavaScriptTaskHandler scriptJavaScriptTaskHandler;

    @Autowired
    private TaskFileStorage taskFileStorage;

    @Autowired
    private ToolCallingManager toolCallingManager;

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

    @Test
    @Timeout(120)
    void testAJavaScriptOfASkillDoesNotRun() {
        Parameters inputParameters = ParametersFactory.create(
            Map.of(
                "input", Map.of(), "script",
                "public static Object perform(Map<String, ?> input, Context context) {\n\treturn 1;\n}"));

        assertThatThrownBy(
            () -> polyglotEngine.execute(
                ScriptSandboxMode.STRICT, null, "java", inputParameters, Map.of(), ScriptCaller.AGENT_SKILL,
                (JobContextAware) createActionContext()))
                    .hasMessageContaining("cannot evaluate Java sources");
    }

    @ParameterizedTest
    @MethodSource("greetScripts")
    @Timeout(120)
    void testExecuteToolReturnsTheOutputOfTheScript(String clusterElementName, String script) {
        Object result = clusterElementDefinitionService.executeTool(
            "script", 1, clusterElementName, Map.of("input", Map.of("name", "John"), "script", script), Map.of(),
            Map.of(), null, null, false);

        assertThat(result).isEqualTo(Map.of("greeting", "Hello John"));
    }

    @ParameterizedTest
    @MethodSource("greetScripts")
    @Timeout(120)
    void testExecuteToolInsideAnActionReturnsTheOutputOfTheScript(String clusterElementName, String script) {
        Object result = clusterElementDefinitionService.executeTool(
            "script", 1, clusterElementName, Map.of("input", Map.of("name", "John"), "script", script), Map.of(),
            Map.of(), (ActionContextAware) createActionContext());

        assertThat(result).isEqualTo(Map.of("greeting", "Hello John"));
    }

    @ParameterizedTest
    @MethodSource("callComponentScripts")
    @Timeout(120)
    void testAgentToolGetsTheInputOfTheModelAndItsConnection(String clusterElementName, String script) {
        ClusterElement clusterElement = createScriptTool(
            clusterElementName, Map.of("my_connection", "testGreeting"),
            Map.of("input", Map.of("name", "=fromAi('name', 'STRING')", "suffix", "!"), "script", script));
        ComponentConnection componentConnection = new ComponentConnection(
            "testGreeting", 1, 1L, Map.of("greeting", "Good morning"), null);
        ClusterElementToolCallbacks clusterElementToolCallbacks = new ClusterElementToolCallbacks(
            aiAgentToolFacade, clusterElementDefinitionService, List.of());

        List<ToolCallback> toolCallbacks = clusterElementToolCallbacks.build(
            clusterElement, Map.of("my_connection", componentConnection), createActionContext());

        assertThat(toolCallbacks).hasSize(1);

        ToolCallback toolCallback = toolCallbacks.getFirst();

        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

        assertThat(toolDefinition.inputSchema()).contains("\"name\"");
        assertThat(toolDefinition.inputSchema()).doesNotContain("\"suffix\"");

        String result = toolCallback.call("{\"name\": \"John\"}");

        assertThat(JsonUtils.readMap(result)).isEqualTo(
            Map.of("connectionCount", 0, "greeting", "Good morning John!"));
    }

    @ParameterizedTest
    @MethodSource("readConnectionsScripts")
    @Timeout(120)
    void testAgentToolUsesOnlyTheConnectionsOfTheScript(String clusterElementName, String script) {
        ToolCallback toolCallback = buildToolCallback(
            createScriptTool(
                clusterElementName, Map.of("my_connection", "testGreeting"),
                Map.of("input", Map.of("connectionName", "=fromAi('connectionName', 'STRING')"), "script", script)),
            createAgentConnections(), createActionContext());

        Map<String, ?> result = JsonUtils.readMap(toolCallback.call("{\"connectionName\": \"my_connection\"}"));

        assertThat(result).isEqualTo(
            Map.of(
                "connection", Map.of(),
                "defaultGreeting", "Good morning John", "namedGreeting", "Good morning John"));

        for (String connectionName : List.of("testModel_1", "testGreeting_1")) {
            assertThatThrownBy(() -> toolCallback.call("{\"connectionName\": \"%s\"}".formatted(connectionName)))
                .hasMessageContaining("Connection with name %s does not exist".formatted(connectionName));
        }
    }

    @ParameterizedTest
    @MethodSource("connectionScripts")
    @Timeout(120)
    void testAgentToolWithoutConnectionsSeesNone(String clusterElementName, String script) {
        ToolCallback toolCallback = buildToolCallback(
            createScriptTool(clusterElementName, Map.of(), Map.of("script", script)), createAgentConnections(),
            createActionContext());

        assertThat(JsonUtils.readMap(toolCallback.call("{}"))).isEqualTo(Map.of("connection", Map.of()));
    }

    @ParameterizedTest
    @MethodSource("connectionScripts")
    @Timeout(120)
    void testAgentToolDoesNotSeeAConnectionOfAnotherComponentWithTheSameName(
        String clusterElementName, String script) {

        ToolCallback toolCallback = buildToolCallback(
            createScriptTool(
                clusterElementName, Map.of("testModel_1", "testGreeting"), Map.of("script", script)),
            createAgentConnections(), createActionContext());

        assertThat(JsonUtils.readMap(toolCallback.call("{}"))).isEqualTo(Map.of("connection", Map.of()));
    }

    @ParameterizedTest
    @MethodSource("greetScripts")
    @Timeout(120)
    void testAgentToolRunsTheScriptThatTheModelWritesWhenTheScriptIsFromAi(String clusterElementName, String script) {
        ToolCallback toolCallback = buildToolCallback(
            createScriptTool(
                clusterElementName, Map.of(),
                Map.of("input", Map.of("name", "John"), "script", "=fromAi('script', 'STRING')")),
            Map.of(), createActionContext());

        String result = toolCallback.call(JsonUtils.write(Map.of("script", script)));

        assertThat(JsonUtils.readMap(result)).isEqualTo(Map.of("greeting", "Hello John"));
    }

    @ParameterizedTest
    @MethodSource("readConnectionsScripts")
    @Timeout(120)
    void testAgentToolUsesAConnectionWithoutSeeingItsValuesWhenTheScriptIsFromAi(
        String clusterElementName, String script) {

        ToolCallback toolCallback = buildToolCallback(
            createScriptTool(
                clusterElementName, Map.of("my_connection", "testGreeting"),
                Map.of("input", Map.of("connectionName", "my_connection"), "script", "=fromAi('script', 'STRING')")),
            createAgentConnections(), createActionContext());

        String result = toolCallback.call(JsonUtils.write(Map.of("script", script)));

        assertThat(JsonUtils.readMap(result)).isEqualTo(
            Map.of(
                "connection", Map.of(), "defaultGreeting", "Good morning John", "namedGreeting",
                "Good morning John"));
    }

    @ParameterizedTest
    @MethodSource("nestedScripts")
    @Timeout(120)
    void testAgentToolCannotReadItsConnectionThroughAnotherScript(String clusterElementName, String script) {
        ToolCallback toolCallback = buildToolCallback(
            createScriptTool(
                clusterElementName, Map.of("my_connection", "testGreeting"),
                Map.of("script", "=fromAi('script', 'STRING')")),
            createAgentConnections(), createActionContext());

        String toolInput = JsonUtils.write(Map.of("script", script));

        assertThatThrownBy(() -> toolCallback.call(toolInput))
            .hasMessageContaining("cannot call the component script")
            .hasMessageNotContaining("Good morning");
    }

    @ParameterizedTest
    @MethodSource("readFileScripts")
    @Timeout(120)
    void testAgentToolCannotCallAComponentWithoutAConnectionOnTheTool(String clusterElementName, String script) {
        READ_FILES.clear();

        ToolCallback toolCallback = buildToolCallback(
            createScriptTool(
                clusterElementName, Map.of("my_connection", "testGreeting"),
                Map.of("script", "=fromAi('script', 'STRING')")),
            createAgentConnections(), createActionContext());

        String toolInput = JsonUtils.write(Map.of("script", script));

        assertThatThrownBy(() -> toolCallback.call(toolInput))
            .hasMessageContaining(
                "cannot call the component testFile, because no connection for it is set on the tool");

        assertThat(READ_FILES).isEmpty();
    }

    @ParameterizedTest
    @MethodSource("disabledScripts")
    @Timeout(120)
    void testAgentToolCannotCallADisabledComponentOrAction(
        String clusterElementName, String script, String expectedMessage) {

        READ_FILES.clear();

        ToolCallback toolCallback = buildToolCallback(
            createScriptTool(
                clusterElementName, Map.of("my_connection", "testGreeting", "testDisabled_1", "testDisabled"),
                Map.of("script", script)),
            Map.of(
                "my_connection", new ComponentConnection("testGreeting", 1, 3L, Map.of(), null),
                "testDisabled_1", new ComponentConnection("testDisabled", 1, 6L, Map.of(), null)),
            createActionContext());

        assertThatThrownBy(() -> toolCallback.call("{}")).hasMessageContaining(expectedMessage);

        assertThat(READ_FILES).isEmpty();
    }

    @ParameterizedTest
    @MethodSource("processFileScripts")
    @Timeout(120)
    void testProcessorCallsAComponentWithoutAConnection(String clusterElementName, String script) throws Exception {
        ItemProcessor<Object, Object> itemProcessor = clusterElementDefinitionService.getClusterElement(
            "script", 1, clusterElementName, ItemProcessor.PROCESSOR);

        Map<String, Object> result = itemProcessor.process(
            Map.of("name", "John"), ParametersFactory.create(Map.of("script", script)),
            ParametersFactory.create(Map.of()),
            contextFactory.createClusterElementContext("script", 1, clusterElementName, null, false));

        assertThat(result).isEqualTo(Map.of("content", "secret"));
    }

    @ParameterizedTest
    @MethodSource("pauseScripts")
    @Timeout(120)
    void testAgentToolThatCallsAWaitingActionFailsWithoutPausingTheAgent(String clusterElementName, String script) {
        ActionContext actionContext = createActionContext();

        ToolCallback toolCallback = buildToolCallback(
            createScriptTool(
                clusterElementName, Map.of("my_connection", "testGreeting"), Map.of("script", script)),
            createAgentConnections(), actionContext);

        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

        ChatResponse chatResponse = new ChatResponse(
            List.of(
                new Generation(
                    AssistantMessage.builder()
                        .toolCalls(
                            List.of(new AssistantMessage.ToolCall("1", "function", toolDefinition.name(), "{}")))
                        .build())));

        ToolExecutionResult toolExecutionResult = toolCallingManager.executeToolCalls(
            new Prompt(
                List.of(new UserMessage("Wait")),
                ToolCallingChatOptions.builder()
                    .toolCallbacks(toolCallback)
                    .build()),
            chatResponse);

        List<Message> messages = toolExecutionResult.conversationHistory();

        ToolResponseMessage toolResponseMessage = (ToolResponseMessage) messages.getLast();

        List<ToolResponseMessage.ToolResponse> toolResponses = toolResponseMessage.getResponses();

        ToolResponseMessage.ToolResponse toolResponse = toolResponses.getFirst();

        assertThat(toolResponse.responseData())
            .contains("An action that a script or a nested agent calls cannot pause the run");
        assertThat(((ActionContextAware) actionContext).getSuspend()).isNull();
    }

    @ParameterizedTest
    @MethodSource("requestApprovalScripts")
    @Timeout(120)
    void testAgentToolThatCallsRequestApprovalFailsBeforeAMessageGoesOut(String clusterElementName, String script) {
        SENT_FORM_URLS.clear();

        ActionContext actionContext = createActionContext();

        ToolCallback toolCallback = buildToolCallback(
            createScriptTool(
                clusterElementName, Map.of("approval_1", "approval", "testChannel_1", "testChannel"),
                Map.of("script", script)),
            Map.of(
                "approval_1", new ComponentConnection("approval", 1, 4L, Map.of(), null),
                "testChannel_1", new ComponentConnection("testChannel", 1, 5L, Map.of(), null)),
            actionContext);

        assertThatThrownBy(() -> toolCallback.call("{}"))
            .hasMessageContaining("An action that a script or a nested agent calls cannot pause the run")
            .hasMessageNotContaining("public URL");

        assertThat(SENT_FORM_URLS).isEmpty();
        assertThat(((ActionContextAware) actionContext).getSuspend()).isNull();
    }

    @ParameterizedTest
    @MethodSource("processItemScripts")
    @Timeout(120)
    void testDataStreamRunsTheScriptOfItsProcessor(String clusterElementName, String script) throws Exception {
        WRITTEN_ITEMS.clear();

        DataStreamStreamActionDefinition actionDefinition = DataStreamStreamAction.of(
            mock(org.springframework.batch.core.job.Job.class), mock(JobLauncher.class),
            new InMemoryBatchJobFactory(
                clusterElementDefinitionService, contextFactory, new DataStreamJobExecutionListener()));

        MultipleConnectionsPerformFunction performFunction =
            (MultipleConnectionsPerformFunction) actionDefinition.getPerform()
                .orElseThrow();

        Map<String, ?> clusterElements = Map.of(
            "source", Map.of("name", "testStream_1", "type", "testStream/v1/read", "parameters", Map.of()),
            "processor",
            Map.of(
                "name", "script_1", "type", "script/v1/" + clusterElementName, "parameters",
                Map.of("script", script)),
            "destination", Map.of("name", "testStream_2", "type", "testStream/v1/write", "parameters", Map.of()));

        performFunction.apply(
            ParametersFactory.create(Map.of()), Map.of(),
            ParametersFactory.create(Map.of("clusterElements", clusterElements)),
            contextFactory.createActionContext(
                "dataStream", 1, "stream", null, null, 1L, 1L, null, null, null, null, true));

        assertThat(WRITTEN_ITEMS).containsExactly(Map.of("greeting", "Hello John"), Map.of("greeting", "Hello Ann"));
    }

    @ParameterizedTest
    @MethodSource("processItemScripts")
    @Timeout(120)
    void testGetClusterElementOfTheProcessorTypeTransformsAnItem(String clusterElementName, String script)
        throws Exception {

        ItemProcessor<Object, Object> itemProcessor = clusterElementDefinitionService.getClusterElement(
            "script", 1, clusterElementName, ItemProcessor.PROCESSOR);

        Map<String, Object> result = itemProcessor.process(
            Map.of("name", "John"), ParametersFactory.create(Map.of("script", script)),
            ParametersFactory.create(Map.of()),
            contextFactory.createClusterElementContext("script", 1, clusterElementName, null, false));

        assertThat(result).isEqualTo(Map.of("greeting", "Hello John"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "javaScript", "python"
    })
    @Timeout(120)
    void testProcessorWithTheDefaultScriptReturnsTheItemUnchanged(String clusterElementName) throws Exception {
        ScriptClusterElementDefinition scriptClusterElementDefinition = "python".equals(clusterElementName)
            ? ScriptPythonItemProcessor.of(polyglotEngine) : ScriptJavaScriptItemProcessor.of(polyglotEngine);

        String defaultScript = scriptClusterElementDefinition.getProperties()
            .stream()
            .map(property -> (String) ((Property.StringProperty) property).getDefaultValue()
                .orElseThrow())
            .findFirst()
            .orElseThrow();

        ItemProcessor<Object, Object> itemProcessor = clusterElementDefinitionService.getClusterElement(
            "script", 1, clusterElementName, ItemProcessor.PROCESSOR);

        Map<String, Object> item = new LinkedHashMap<>();

        item.put("zip", "10000");
        item.put("name", "${name}");
        item.put("address", "Main Street");
        item.put("email", "john@example.com");

        Map<String, Object> result = itemProcessor.process(
            item, ParametersFactory.create(Map.of("script", defaultScript)), ParametersFactory.create(Map.of()),
            contextFactory.createClusterElementContext("script", 1, clusterElementName, null, false));

        assertThat(result).containsExactlyEntriesOf(item);
    }

    private ToolCallback buildToolCallback(
        ClusterElement clusterElement, Map<String, ComponentConnection> componentConnections,
        ActionContext actionContext) {

        ClusterElementToolCallbacks clusterElementToolCallbacks = new ClusterElementToolCallbacks(
            aiAgentToolFacade, clusterElementDefinitionService, List.of());

        List<ToolCallback> toolCallbacks = clusterElementToolCallbacks.build(
            clusterElement, componentConnections, actionContext);

        assertThat(toolCallbacks).hasSize(1);

        return toolCallbacks.getFirst();
    }

    private static Stream<Arguments> callComponentScripts() {
        return Stream.of(
            Arguments.of(
                "javaScript",
                """
                    function perform(input, connection, context) {
                        context.log("info", "Greeting " + input.name);

                        return {
                            connectionCount: Object.keys(connection).length,
                            greeting: context.component.testGreeting.greet(
                                {name: input.name + input.suffix}, "my_connection")
                        };
                    }"""),
            Arguments.of(
                "python",
                """
                    def perform(input, connection, context):
                        context.log("info", "Greeting " + input["name"])

                        return {
                            "connectionCount": len(connection),
                            "greeting": context.component.testGreeting.greet(
                                {"name": input["name"] + input["suffix"]}, "my_connection")
                        }"""));
    }

    private static Stream<Arguments> connectionScripts() {
        return Stream.of(
            Arguments.of(
                "javaScript",
                """
                    function perform(input, connection, context) {
                        return {connection: connection};
                    }"""),
            Arguments.of(
                "python",
                """
                    def perform(input, connection, context):
                        return {"connection": connection}"""));
    }

    private static Stream<Arguments> disabledScripts() {
        Map<String, String> actionNames = Map.of("testDisabled", "run", "testGreeting", "disabled");

        return actionNames.entrySet()
            .stream()
            .flatMap(
                entry -> Stream.of(
                    Arguments.of(
                        "javaScript",
                        """
                            function perform(input, context) {
                                return context.component.COMPONENT.ACTION({});
                            }""".replace("COMPONENT", entry.getKey())
                            .replace("ACTION", entry.getValue()),
                        "Unknown identifier: " + entry.getValue()),
                    Arguments.of(
                        "python",
                        """
                            def perform(input, context):
                                return context.component.COMPONENT.ACTION({})""".replace("COMPONENT", entry.getKey())
                            .replace("ACTION", entry.getValue()),
                        "no attribute '%s'".formatted(entry.getValue()))));
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private static Object greet(Parameters inputParameters, Parameters connectionParameters, ActionContext context) {
        return "%s %s".formatted(
            connectionParameters.getRequiredString("greeting"), inputParameters.getRequiredString("name"));
    }

    private static Stream<Arguments> greetScripts() {
        return Stream.of(
            Arguments.of(
                "javaScript",
                """
                    function perform(input, context) {
                        return {greeting: "Hello " + input.name};
                    }"""),
            Arguments.of(
                "python",
                """
                    def perform(input, context):
                        return {"greeting": "Hello " + input["name"]}"""));
    }

    private static Stream<Arguments> nestedScripts() {
        List<String> arguments = List.of(
            "\"my_connection\"",
            "null, {\"tools\": [{\"type\": \"testGreeting/v1/greet\", \"connection\": \"my_connection\"}]}");

        return arguments.stream()
            .flatMap(
                argument -> Stream.of(
                    Arguments.of(
                        "javaScript",
                        """
                            function perform(input, context) {
                                const script = "function perform(input, connection, context) { return connection; }";

                                return context.component.script.javascript({script: script}, ARGUMENTS);
                            }""".replace("ARGUMENTS", argument)),
                    Arguments.of(
                        "python",
                        """
                            def perform(input, context):
                                script = "def perform(input, connection, context):\\n\\treturn connection"

                                return context.component.script.python({"script": script}, ARGUMENTS)"""
                            .replace("ARGUMENTS", argument.replace("null", "None")))));
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private static Object pause(Parameters inputParameters, Parameters connectionParameters, ActionContext context) {
        context.suspend(new ActionContext.Suspend(Map.of(), null));

        return null;
    }

    private static Stream<Arguments> pauseScripts() {
        return Stream.of(
            Arguments.of(
                "javaScript",
                """
                    function perform(input, context) {
                        return context.component.testGreeting.pause({});
                    }"""),
            Arguments.of(
                "python",
                """
                    def perform(input, context):
                        return context.component.testGreeting.pause({})"""));
    }

    private static Stream<Arguments> readConnectionsScripts() {
        return Stream.of(
            Arguments.of(
                "javaScript",
                """
                    function perform(input, connection, context) {
                        return {
                            connection: connection,
                            defaultGreeting: context.component.testGreeting.greet({name: "John"}),
                            namedGreeting: context.component.testGreeting.greet({name: "John"}, input.connectionName)
                        };
                    }"""),
            Arguments.of(
                "python",
                """
                    def perform(input, connection, context):
                        greeting = context.component.testGreeting

                        return {
                            "connection": connection,
                            "defaultGreeting": greeting.greet({"name": "John"}),
                            "namedGreeting": greeting.greet({"name": "John"}, input["connectionName"])
                        }"""));
    }

    private static Stream<Arguments> processFileScripts() {
        return Stream.of(
            Arguments.of(
                "javaScript",
                """
                    function perform(input, context) {
                        return {content: context.component.testFile.read({})};
                    }"""),
            Arguments.of(
                "python",
                """
                    def perform(input, context):
                        return {"content": context.component.testFile.read({})}"""));
    }

    private static Stream<Arguments> processItemScripts() {
        return Stream.of(
            Arguments.of(
                "javaScript",
                """
                    function perform(input, context) {
                        return {greeting: "Hello " + input.item.name};
                    }"""),
            Arguments.of(
                "python",
                """
                    def perform(input, context):
                        return {"greeting": "Hello " + input["item"]["name"]}"""));
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private static Object readFile(
        Parameters inputParameters, Parameters connectionParameters, ActionContext context) {

        READ_FILES.add("secret");

        return "secret";
    }

    private static Stream<Arguments> readFileScripts() {
        List<String> calls = List.of(
            "testFile.read({})",
            "testGreeting.greet({\"name\": \"John\"}, \"my_connection\", " +
                "{\"tools\": [{\"type\": \"testFile/v1/read\"}]})",
            "testGreeting.greet({\"name\": \"John\"}, \"my_connection\", " +
                "{\"tools\": [{\"type\": \"testGreeting/v1/greet\", \"clusterElements\": " +
                "{\"model\": {\"type\": \"testFile/v1/read\"}}}]})");

        return calls.stream()
            .flatMap(
                call -> Stream.of(
                    Arguments.of(
                        "javaScript",
                        """
                            function perform(input, context) {
                                return context.component.CALL;
                            }""".replace("CALL", call)),
                    Arguments.of(
                        "python",
                        """
                            def perform(input, context):
                                return context.component.CALL""".replace("CALL", call))));
    }

    private static Stream<Arguments> requestApprovalScripts() {
        return Stream.of(
            Arguments.of(
                "javaScript",
                """
                    function perform(input, context) {
                        return context.component.approval.requestApproval(
                            {formTitle: "Pay"}, null, {approvalChannels: [{type: "testChannel/v1/sendApproval"}]});
                    }"""),
            Arguments.of(
                "python",
                """
                    def perform(input, context):
                        return context.component.approval.requestApproval(
                            {"formTitle": "Pay"}, None,
                            {"approvalChannels": [{"type": "testChannel/v1/sendApproval"}]})"""));
    }

    private ActionContext createActionContext() {
        return contextFactory.createActionContext(
            "aiAgent", 1, "chat", null, null, 1L, 1L, null, null, null, null, false);
    }

    private static Map<String, ComponentConnection> createAgentConnections() {
        Map<String, ComponentConnection> componentConnections = new LinkedHashMap<>();

        componentConnections.put(
            "testModel_1", new ComponentConnection("testModel", 1, 1L, Map.of("token", "model-token"), null));
        componentConnections.put(
            "testGreeting_1", new ComponentConnection("testGreeting", 1, 2L, Map.of("greeting", "Foreign"), null));
        componentConnections.put(
            "my_connection",
            new ComponentConnection("testGreeting", 1, 3L, Map.of("greeting", "Good morning"), null));

        return componentConnections;
    }

    private static ClusterElement createScriptTool(
        String clusterElementName, Map<String, String> connectionComponentNames, Map<String, ?> parameters) {

        Map<String, Object> connections = new HashMap<>();

        for (Map.Entry<String, String> entry : connectionComponentNames.entrySet()) {
            connections.put(entry.getKey(), Map.of("componentName", entry.getValue(), "componentVersion", 1));
        }

        return new ClusterElement(
            null, null, Map.of("connections", connections), null, "script/v1/" + clusterElementName, parameters,
            "script_1");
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
                aiAgentToolFacade, clusterElementDefinitionService, _ -> toolCallingManager, List.of());
        }

        @Bean
        Evaluator evaluator() {
            return SpelEvaluator.builder()
                .methodExecutor("fromAi", new FromAi())
                .build();
        }

        @Bean("approval_v1_ComponentHandler")
        ApprovalComponentHandler approvalComponentHandler(
            ClusterElementDefinitionService clusterElementDefinitionService) {

            return new ApprovalComponentHandler(clusterElementDefinitionService);
        }

        @Bean
        ComponentHandler testChannelComponentHandler() {
            ComponentDefinition componentDefinition = component("testChannel")
                .title("Test Channel")
                .clusterElements(
                    ComponentDsl.<ApprovalChannelFunction>clusterElement("sendApproval")
                        .title("Send Approval")
                        .type(ApprovalChannelFunction.APPROVAL_CHANNELS)
                        .object(
                            () -> (inputParameters, connectionParameters, formUrl, context) -> SENT_FORM_URLS.add(
                                formUrl)));

            return () -> componentDefinition;
        }

        @Bean
        ComponentVisibilityProvider componentVisibilityProvider() {
            return new ComponentVisibilityProvider() {

                @Override
                public boolean isVisible(String componentName) {
                    return !componentName.equals("testDisabled");
                }

                @Override
                public boolean isActionVisible(String componentName, String actionName) {
                    return isVisible(componentName) && !actionName.equals("disabled");
                }
            };
        }

        @Bean
        ComponentHandler testDisabledComponentHandler() {
            ComponentDefinition componentDefinition = component("testDisabled")
                .title("Test Disabled")
                .actions(
                    action("run")
                        .title("Run")
                        .output()
                        .perform(ScriptComponentHandlerIntTest::readFile));

            return () -> componentDefinition;
        }

        @Bean
        ComponentHandler testFileComponentHandler() {
            ComponentDefinition componentDefinition = component("testFile")
                .title("Test File")
                .actions(
                    action("read")
                        .title("Read")
                        .output()
                        .perform(ScriptComponentHandlerIntTest::readFile));

            return () -> componentDefinition;
        }

        @Bean
        ComponentHandler testGreetingComponentHandler() {
            ComponentDefinition componentDefinition = component("testGreeting")
                .title("Test Greeting")
                .actions(
                    action("disabled")
                        .title("Disabled")
                        .output()
                        .perform(ScriptComponentHandlerIntTest::readFile),
                    action("greet")
                        .title("Greet")
                        .properties(string("name"))
                        .output()
                        .perform(ScriptComponentHandlerIntTest::greet),
                    action("pause")
                        .title("Pause")
                        .output()
                        .perform(ScriptComponentHandlerIntTest::pause));

            return () -> componentDefinition;
        }

        @Bean
        JobService jobService() {
            return mock(JobService.class);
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
        ComponentHandler testStreamComponentHandler() {
            ComponentDefinition componentDefinition = component("testStream")
                .title("Test Stream")
                .clusterElements(
                    ComponentDsl.<ItemReader>clusterElement("read")
                        .title("Read")
                        .type(ItemReader.SOURCE)
                        .object(TestItemReader::new),
                    ComponentDsl.<ItemWriter>clusterElement("write")
                        .title("Write")
                        .type(ItemWriter.DESTINATION)
                        .object(TestItemWriter::new));

            return () -> componentDefinition;
        }

        @Bean
        ToolCallingManager toolCallingManager() {
            return DefaultToolCallingManager.builder()
                .build();
        }
    }

    private static class TestItemReader implements ItemReader {

        private final Iterator<String> names = List.of("John", "Ann")
            .iterator();

        @Override
        public Map<String, Object> read() {
            return names.hasNext() ? Map.of("name", names.next()) : null;
        }
    }

    private static class TestItemWriter implements ItemWriter {

        @Override
        public void write(List<? extends Map<String, Object>> items) {
            WRITTEN_ITEMS.addAll(items);
        }
    }
}
