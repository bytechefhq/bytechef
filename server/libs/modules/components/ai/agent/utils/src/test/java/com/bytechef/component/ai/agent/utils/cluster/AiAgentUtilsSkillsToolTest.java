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

package com.bytechef.component.ai.agent.utils.cluster;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import com.bytechef.automation.ai.agent.domain.AiAgent;
import com.bytechef.automation.ai.agent.domain.AiAgentElement;
import com.bytechef.automation.ai.agent.util.AiAgentWorkflowUtils;
import com.bytechef.automation.ai.agent.util.AiAgentWorkflowUtils.ResolvedTool;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.component.ai.agent.utils.test.util.AiAgentUtilsTestUtils;
import com.bytechef.component.ai.agent.utils.workflow.connection.SkillComponentConnectionFactory;
import com.bytechef.component.ai.llm.tool.ClusterElementConnections;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.Property;
import com.bytechef.component.definition.ai.agent.BaseToolFunction;
import com.bytechef.platform.ai.skill.facade.AiSkillFacade;
import com.bytechef.platform.ai.skill.facade.AiSkillVersionDownload;
import com.bytechef.platform.ai.skill.facade.AiSkillVersionSelector;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ClusterElementContextAware;
import com.bytechef.platform.component.definition.JobContextAware;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.domain.ConnectionDefinition;
import com.bytechef.platform.component.polyglot.ScriptSandboxMode;
import com.bytechef.platform.component.runner.PolyglotEngine;
import com.bytechef.platform.component.runner.ScriptCaller;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.platform.configuration.domain.ClusterElementMap;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.commons.lang3.StringUtils;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.core.type.TypeReference;

/**
 * @author Ivica Cardic
 */
@ExtendWith({
    MockitoExtension.class, ObjectMapperSetupExtension.class
})
class AiAgentUtilsSkillsToolTest {

    @Mock
    private AiSkillFacade aiSkillFacade;

    @Mock
    private ClusterElementContextAware context;

    @Mock
    private Parameters connectionParameters;

    @Mock
    private Parameters extensions;

    @Mock
    private Parameters inputParameters;

    @Mock
    private PolyglotEngine polyglotEngine;

    private AiAgentUtilsSkillsTool agentUtilsSkillsTool;

    @BeforeEach
    void setUp() {
        agentUtilsSkillsTool = new AiAgentUtilsSkillsTool(aiSkillFacade, polyglotEngine);
    }

    @Test
    void testApplyWithEmptySkillsListThrows() {
        when(inputParameters.getList("skills", Long.class, List.of())).thenReturn(List.of());

        assertThrows(IllegalArgumentException.class, this::invokeApply);
        verifyNoInteractions(aiSkillFacade);
    }

    @Test
    void testApplyWithValidSkillFetchesZipBytes() throws Exception {
        byte[] zipBytes = AiAgentUtilsTestUtils.createZipWithMdFile("skill1/SKILL.md",
            AiAgentUtilsTestUtils.createSkillMd("Test Skill", "Do something useful."));

        when(inputParameters.getList("skills", Long.class, List.of())).thenReturn(List.of(42L));
        whenSkillVersion(42L, zipBytes);

        ToolCallbackProvider toolCallbackProvider = invokeApply();

        assertNotNull(toolCallbackProvider);
        verify(aiSkillFacade).getAiSkillVersionDownload(eq(42L), any());
    }

    @Test
    void testApplyWithNullSkillItemCollectsError() {
        when(inputParameters.getList("skills", Long.class, List.of()))
            .thenReturn(Collections.singletonList(null));

        IllegalStateException exception = assertThrows(IllegalStateException.class, this::invokeApply);

        assertTrue(exception.getMessage()
            .contains("Failed to load 1 of 1"));
        assertTrue(exception.getMessage()
            .contains("Unexpected null skill item"));
    }

    @Test
    void testApplyWithSkillLoadFailureCollectsError() {
        when(inputParameters.getList("skills", Long.class, List.of())).thenReturn(List.of(99L));
        when(aiSkillFacade.getAiSkillVersionDownload(eq(99L), any()))
            .thenThrow(new IllegalArgumentException("AiSkill not found with id: 99"));

        IllegalStateException exception = assertThrows(IllegalStateException.class, this::invokeApply);

        assertTrue(exception.getMessage()
            .contains("Failed to load 1 of 1"));
        assertTrue(exception.getMessage()
            .contains("Failed to load skill ID 99"));
    }

    @Test
    void testApplyAccumulatesMultipleErrors() {
        when(inputParameters.getList("skills", Long.class, List.of()))
            .thenReturn(Arrays.asList(null, 77L));
        when(aiSkillFacade.getAiSkillVersionDownload(eq(77L), any()))
            .thenThrow(new IllegalArgumentException("AiSkill not found with id: 77"));

        IllegalStateException exception = assertThrows(IllegalStateException.class, this::invokeApply);

        assertTrue(exception.getMessage()
            .contains("Failed to load 2 of 2"));
    }

    @Test
    void testApplyWithMultipleValidSkillsFetchesAll() throws Exception {
        byte[] zipBytes1 = AiAgentUtilsTestUtils.createZipWithMdFile("skill1/SKILL.md",
            AiAgentUtilsTestUtils.createSkillMd("Skill 1", "First skill."));
        byte[] zipBytes2 = AiAgentUtilsTestUtils.createZipWithMdFile("skill2/SKILL.md",
            AiAgentUtilsTestUtils.createSkillMd("Skill 2", "Second skill."));

        when(inputParameters.getList("skills", Long.class, List.of())).thenReturn(List.of(1L, 2L));
        whenSkillVersion(1L, zipBytes1);
        whenSkillVersion(2L, zipBytes2);

        ToolCallbackProvider toolCallbackProvider = invokeApply();

        assertNotNull(toolCallbackProvider);
        verify(aiSkillFacade).getAiSkillVersionDownload(eq(1L), any());
        verify(aiSkillFacade).getAiSkillVersionDownload(eq(2L), any());
    }

    @Test
    void testApplyScriptToolDeclaresInputAndPassesItToScript() throws Exception {
        String script = "function perform(input, context) {\n    return input.commits;\n}\n";

        byte[] zipBytes = AiAgentUtilsTestUtils.createZipWithEntries(
            Map.of(
                "release-notes/SKILL.md",
                AiAgentUtilsTestUtils.createSkillMd("release-notes", "Turns commits into release notes."),
                "release-notes/scripts/group_commits.js", script));

        when(inputParameters.getList("skills", Long.class, List.of())).thenReturn(List.of(1L));
        whenSkillVersion(1L, zipBytes);
        when(polyglotEngine.execute(
            eq(ScriptSandboxMode.STRICT), isNull(), eq("js"), any(Parameters.class), eq(Map.of()),
            eq(ScriptCaller.AGENT_SKILL),
            eq(context))).thenReturn(Map.of());

        ToolCallback scriptToolCallback = Arrays.stream(invokeApply().getToolCallbacks())
            .filter(toolCallback -> "release_notes_group_commits".equals(toolCallback.getToolDefinition()
                .name()))
            .findFirst()
            .orElseThrow();

        ToolDefinition toolDefinition = scriptToolCallback.getToolDefinition();

        Map<String, Object> inputSchema = JsonUtils.readMap(toolDefinition.inputSchema(), Object.class);

        assertThat(inputSchema).containsEntry("required", List.of("input"));
        assertThat(inputSchema).extractingByKey("properties", InstanceOfAssertFactories.MAP)
            .containsKey("input");
        assertThat(toolDefinition.description()).contains("scripts/group_commits.js", "release-notes");

        scriptToolCallback.call("{\"input\": {\"commits\": [\"feat: add skills tool\"]}}");

        ArgumentCaptor<Parameters> parametersArgumentCaptor = ArgumentCaptor.forClass(Parameters.class);

        verify(polyglotEngine).execute(
            eq(ScriptSandboxMode.STRICT), isNull(), eq("js"), parametersArgumentCaptor.capture(), eq(Map.of()),
            eq(ScriptCaller.AGENT_SKILL), eq(context));

        Parameters scriptParameters = parametersArgumentCaptor.getValue();

        assertThat(scriptParameters.getRequiredString("script")).isEqualTo(script);
        assertThat(scriptParameters.getMap("input")).isEqualTo(Map.of("commits", List.of("feat: add skills tool")));
    }

    @Test
    void testApplyNamesTheScriptToolAfterTheOutermostSkillFile() throws Exception {
        Map<String, String> entries = new LinkedHashMap<>();

        entries.put("SKILL.md", AiAgentUtilsTestUtils.createSkillMd("refunds", "Refund rules."));
        entries.put("examples/SKILL.md", AiAgentUtilsTestUtils.createSkillMd("example", "An example."));
        entries.put("scripts/lookup.js", "function perform(input, context) {\n    return 1;\n}\n");

        when(inputParameters.getList("skills", Long.class, List.of())).thenReturn(List.of(1L));
        whenSkillVersion(1L, AiAgentUtilsTestUtils.createZipWithEntries(entries));

        assertThat(invokeApply().getToolCallbacks())
            .extracting(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .contains("refunds_lookup");
    }

    @Test
    void testApplyGivesAScriptOnlyTheConnectionsOfTheSkillsTool() throws Exception {
        byte[] zipBytes = AiAgentUtilsTestUtils.createZipWithEntries(
            Map.of(
                "release-notes/SKILL.md", AiAgentUtilsTestUtils.createSkillMd("release-notes", "Write release notes."),
                "release-notes/scripts/group-commits.js", "function perform(input, context) {\n    return 1;\n}\n"));

        when(inputParameters.getList("skills", Long.class, List.of())).thenReturn(List.of(1L));
        whenSkillVersion(1L, zipBytes);

        ComponentConnection slackConnection = new ComponentConnection(
            "slack", 1, 2L, Map.of("token", "slack"), null);

        ToolCallbackProvider toolCallbackProvider = invokeApply(
            ParametersFactory.create(
                Map.of("connections", Map.of("my_slack", Map.of("componentName", "slack", "componentVersion", 1)))),
            Map.of(
                "openAi_1", new ComponentConnection("openAi", 1, 1L, Map.of("token", "model"), null),
                "my_slack", slackConnection));

        ToolCallback scriptToolCallback = Arrays.stream(toolCallbackProvider.getToolCallbacks())
            .filter(toolCallback -> "release_notes_group_commits".equals(toolCallback.getToolDefinition()
                .name()))
            .findFirst()
            .orElseThrow();

        scriptToolCallback.call("{\"input\": {}}");

        verify(polyglotEngine).execute(
            eq(ScriptSandboxMode.STRICT), isNull(), eq("js"), any(Parameters.class),
            eq(Map.of("my_slack", slackConnection)), eq(ScriptCaller.AGENT_SKILL), eq(context));
    }

    @Test
    void testApplyGivesAScriptTheConnectionsThatTheConnectionFactorySets() throws Exception {
        mockSkill(1L, "context.component.slack.sendMessage({});");
        mockSkill(2L, "context.component.Jira.createIssue({}); context.component.logger.info({});");

        ClusterElementMap clusterElementMap = createAgentClusterElementMap(1L, 2L);

        ClusterElement skillsClusterElement = getSkillsClusterElement(clusterElementMap);

        Map<String, ComponentConnection> componentConnections = createSkillConnections(skillsClusterElement);

        assertThat(componentConnections).containsOnlyKeys("slack", "Jira");

        Map<String, ComponentConnection> agentConnections = new HashMap<>(componentConnections);

        agentConnections.put("openAi_1", createConnection("openAi"));

        assertThat(callScriptTool(clusterElementMap, agentConnections)).isEqualTo(componentConnections);
    }

    @Test
    void testApplyGivesAScriptAConnectionOnlyWithItsOwnComponent() throws Exception {
        mockSkill(1L, "context.component.slack.sendMessage({});");

        assertThat(callScriptTool(createAgentClusterElementMap(1L), Map.of("slack", createConnection("openAi"))))
            .isEmpty();
    }

    @Test
    void testApplyFindsAConnectionWhenTheScriptWritesTheComponentInAnotherCase() throws Exception {
        mockSkill(1L, "context.component.slack.sendMessage({});");

        ComponentConnection slackConnection = createConnection("slack");

        assertThat(callScriptTool(createAgentClusterElementMap(1L), Map.of("Slack", slackConnection)))
            .containsOnly(Map.entry("slack", slackConnection));
    }

    @Test
    void testApplyPrefersTheConnectionInTheCaseThatTheScriptWrites() throws Exception {
        mockSkill(1L, "context.component.slack.sendMessage({});");

        ComponentConnection slackConnection = createConnection("slack");
        ComponentConnection otherSlackConnection = new ComponentConnection("slack", 1, 2L, Map.of(), null);

        assertThat(
            callScriptTool(
                createAgentClusterElementMap(1L), Map.of("slack", slackConnection, "Slack", otherSlackConnection)))
                    .containsOnly(Map.entry("slack", slackConnection));
    }

    @Test
    void testApplyGivesAChangedSkillNoConnectionOfAnotherElement() throws Exception {
        mockSkill(1L, "context.component.slack.sendMessage({});");

        ClusterElementMap clusterElementMap = createAgentClusterElementMap(1L);

        Map<String, ComponentConnection> agentConnections = new HashMap<>(
            createSkillConnections(getSkillsClusterElement(clusterElementMap)));

        agentConnections.put("openAi_1", createConnection("openAi"));
        agentConnections.put("gmail", createConnection("gmail"));

        mockSkill(
            1L,
            "context.component.slack.sendMessage({}); context.component.openAi.ask({}); " +
                "context.component.openAi_1.ask({}); context.component.gmail.sendEmail({});");

        assertThat(callScriptTool(clusterElementMap, agentConnections)).containsOnlyKeys("slack");
    }

    @Test
    void testApplyAsksForTheVersionOfTheWorkflowAndJobOfAClusterElementContext() throws Exception {
        when(context.getWorkflowId()).thenReturn("workflow");
        when(context.getJobId()).thenReturn(5L);

        assertThat(applyAndGetSelector(context)).isEqualTo(new AiSkillVersionSelector("workflow", 5L, null));
    }

    @Test
    void testApplyAsksForTheVersionOfTheWorkflowAndJobOfAnActionContext() throws Exception {
        assertThat(applyAndGetSelector(mockActionContext("workflow", 5L)))
            .isEqualTo(new AiSkillVersionSelector("workflow", 5L, null));
    }

    @Test
    void testApplyInANestedAgentAsksForTheVersionOfTheOuterWorkflow() throws Exception {
        ActionContext outerActionContext = mockActionContext("workflow", 5L);
        ActionContext nestedAgentContext = mock(
            ActionContext.class, withSettings().extraInterfaces(JobContextAware.class));

        JobContextAware jobContextAware = (JobContextAware) nestedAgentContext;

        when(jobContextAware.getJobId()).thenReturn(5L);
        when(jobContextAware.toActionContext("aiAgentUtils", 1, "skillsTool", null)).thenReturn(outerActionContext);

        assertThat(applyAndGetSelector(nestedAgentContext))
            .isEqualTo(new AiSkillVersionSelector("workflow", 5L, null));
    }

    @Test
    void testApplyInAnEditorRunLeavesOutTheIdOfTheTestJob() throws Exception {
        when(context.getWorkflowId()).thenReturn("workflow");
        when(context.isEditorEnvironment()).thenReturn(true);

        assertThat(applyAndGetSelector(context)).isEqualTo(new AiSkillVersionSelector("workflow", null, null));

        verify(context, never()).getJobId();
    }

    @Test
    void testApplyAsksForThePinnedVersion() throws Exception {
        when(context.getWorkflowId()).thenReturn("workflow");
        when(context.getJobId()).thenReturn(5L);
        when(inputParameters.get("skillVersions"))
            .thenReturn(List.of(Map.of("skillId", 42, "version", 3), Map.of("skillId", 43, "version", 1)));

        assertThat(applyAndGetSelector(context)).isEqualTo(new AiSkillVersionSelector("workflow", 5L, 3));
    }

    @Test
    void testApplyStopsAtAnUnreadablePinnedVersion() {
        when(inputParameters.getList("skills", Long.class, List.of())).thenReturn(List.of(42L));
        when(inputParameters.get("skillVersions")).thenReturn(List.of(Map.of("skillId", 42)));

        assertThatThrownBy(this::invokeApply)
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("without a version number");
    }

    @Test
    void testDefinitionOffersTheFixedVersionsOfSkills() {
        List<? extends Property> properties = agentUtilsSkillsTool.getClusterElementDefinition()
            .getProperties();

        Property skillVersionsProperty = properties.stream()
            .filter(property -> "skillVersions".equals(property.getName()))
            .findFirst()
            .orElseThrow();

        assertThat(skillVersionsProperty.getAdvancedOption()).isTrue();
        assertThat(skillVersionsProperty.getExpressionEnabled()).isFalse();
    }

    @Test
    void testApplyWithoutAWorkflowIdAsksForTheVersionOfTheJob() throws Exception {
        when(context.getJobId()).thenReturn(5L);

        assertThat(applyAndGetSelector(context)).isEqualTo(new AiSkillVersionSelector(null, 5L, null));
    }

    @Test
    void testApplyWithoutAJobAwareContextAsksForTheLatestVersion() throws Exception {
        assertThat(applyAndGetSelector(mock(Context.class))).isEqualTo(new AiSkillVersionSelector(null, null, null));
    }

    @Test
    void testClusterElementDefinitionNotNull() {
        assertNotNull(agentUtilsSkillsTool.getClusterElementDefinition());
    }

    private Map<String, ComponentConnection> callScriptTool(
        ClusterElementMap clusterElementMap, Map<String, ComponentConnection> agentConnections) throws Exception {

        ClusterElement skillsClusterElement = getSkillsClusterElement(clusterElementMap);

        inputParameters = ParametersFactory.create(skillsClusterElement.getParameters());

        ToolCallbackProvider toolCallbackProvider = invokeApply(
            ParametersFactory.create(skillsClusterElement.getExtensions()),
            ClusterElementConnections.of(clusterElementMap, skillsClusterElement, agentConnections));

        ToolCallback scriptToolCallback = Arrays.stream(toolCallbackProvider.getToolCallbacks())
            .filter(toolCallback -> "skill_1_main".equals(toolCallback.getToolDefinition()
                .name()))
            .findFirst()
            .orElseThrow();

        scriptToolCallback.call("{\"input\": {}}");

        ArgumentCaptor<Map<String, ComponentConnection>> componentConnectionsArgumentCaptor = ArgumentCaptor.captor();

        verify(polyglotEngine).execute(
            eq(ScriptSandboxMode.STRICT), isNull(), eq("js"), any(Parameters.class),
            componentConnectionsArgumentCaptor.capture(), eq(ScriptCaller.AGENT_SKILL), eq(context));

        return componentConnectionsArgumentCaptor.getValue();
    }

    private static ClusterElementMap createAgentClusterElementMap(long... skillIds) {
        AiAgent agent = new AiAgent();

        agent.setTitle("Release agent");
        agent.setUuid(UUID.randomUUID());

        List<AiAgentElement> agentElements = new ArrayList<>();

        AiAgentElement modelElement = new AiAgentElement(1L, AiAgentElement.KIND_MODEL);

        modelElement.setId(1L);
        modelElement.setNodeName("openAi_1");
        modelElement.setParameters(Map.of("provider", "openAi", "model", "gpt-4o"));

        agentElements.add(modelElement);

        for (long skillId : skillIds) {
            AiAgentElement skillElement = new AiAgentElement(1L, AiAgentElement.KIND_SKILL);

            skillElement.setId(skillId + 1);
            skillElement.setPosition((int) skillId);
            skillElement.setReferenceId(skillId);

            agentElements.add(skillElement);
        }

        Map<String, ?> definition = JsonUtils.readMap(
            AiAgentWorkflowUtils.generate(
                agent, List.of(), agentElements, referenceId -> null, null, channelType -> null,
                (componentName, componentVersion, clusterElementName) -> ResolvedTool.UNRESOLVED));

        List<Map<String, ?>> tasks = MapUtils.getRequiredList(definition, "tasks", new TypeReference<>() {});

        Map<String, ?> agentTask = tasks.stream()
            .filter(task -> task.containsKey("clusterElements"))
            .findFirst()
            .orElseThrow();

        Map<String, Object> clusterElements = new HashMap<>(
            MapUtils.getRequiredMap(agentTask, "clusterElements", Object.class));

        List<Object> tools = new ArrayList<>((List<?>) clusterElements.get("tools"));

        tools.add(
            Map.of(
                "name", "script_1", "type", "script/v1/javaScript", "parameters", Map.of(), "connections",
                Map.of("gmail", Map.of("componentName", "gmail", "componentVersion", 1))));

        clusterElements.put("tools", tools);

        return ClusterElementMap.of(Map.of("clusterElements", clusterElements));
    }

    private static ComponentConnection createConnection(String componentName) {
        return new ComponentConnection(componentName, 1, 1L, Map.of("token", componentName), null);
    }

    private Map<String, ComponentConnection> createSkillConnections(ClusterElement skillsClusterElement) {
        ComponentDefinitionService componentDefinitionService = mock(ComponentDefinitionService.class);

        when(componentDefinitionService.getComponentDefinition(anyString(), isNull())).thenAnswer(
            invocation -> {
                String componentName = invocation.getArgument(0);

                ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

                if (!"logger".equals(componentName)) {
                    when(componentDefinition.getConnection()).thenReturn(mock(ConnectionDefinition.class));
                    when(componentDefinition.getVersion()).thenReturn(1);
                }

                return componentDefinition;
            });

        SkillComponentConnectionFactory skillComponentConnectionFactory = new SkillComponentConnectionFactory(
            aiSkillFacade, componentDefinitionService);

        Map<String, ComponentConnection> componentConnections = new HashMap<>();

        skillComponentConnectionFactory.create(null, "aiAgent_1", skillsClusterElement.getParameters())
            .forEach(
                componentConnection -> componentConnections.put(
                    componentConnection.key(),
                    createConnection(StringUtils.uncapitalize(componentConnection.componentName()))));

        return componentConnections;
    }

    private static ClusterElement getSkillsClusterElement(ClusterElementMap clusterElementMap) {
        return clusterElementMap.getClusterElements(BaseToolFunction.TOOLS)
            .stream()
            .filter(clusterElement -> "skillsTool".equals(clusterElement.getClusterElementName()))
            .findFirst()
            .orElseThrow();
    }

    private void mockSkill(long skillId, String statements) {
        String skillName = "skill-" + skillId;

        byte[] zipBytes = AiAgentUtilsTestUtils.createZipWithEntries(
            Map.of(
                skillName + "/SKILL.md", AiAgentUtilsTestUtils.createSkillMd(skillName, "Do the work."),
                skillName + "/scripts/main.js", "function perform(input, context) {\n    " + statements + "\n}\n"));

        whenSkillVersion(skillId, zipBytes);
    }

    private AiSkillVersionSelector applyAndGetSelector(Context applyContext) throws Exception {
        byte[] zipBytes = AiAgentUtilsTestUtils.createZipWithMdFile(
            "skill1/SKILL.md", AiAgentUtilsTestUtils.createSkillMd("Test Skill", "Do something useful."));

        when(inputParameters.getList("skills", Long.class, List.of())).thenReturn(List.of(42L));

        whenSkillVersion(42L, zipBytes);

        assertNotNull(invokeApply(applyContext));

        ArgumentCaptor<AiSkillVersionSelector> selectorArgumentCaptor = ArgumentCaptor.forClass(
            AiSkillVersionSelector.class);

        verify(aiSkillFacade).getAiSkillVersionDownload(eq(42L), selectorArgumentCaptor.capture());

        return selectorArgumentCaptor.getValue();
    }

    private ToolCallbackProvider invokeApply() throws Exception {
        return invokeApply(context);
    }

    private ToolCallbackProvider invokeApply(Context applyContext) throws Exception {
        return invokeApply(extensions, Map.of(), applyContext);
    }

    private ToolCallbackProvider invokeApply(
        Parameters extensions, Map<String, ComponentConnection> componentConnections) throws Exception {

        return invokeApply(extensions, componentConnections, context);
    }

    private ToolCallbackProvider invokeApply(
        Parameters extensions, Map<String, ComponentConnection> componentConnections, Context applyContext)
        throws Exception {

        Method applyMethod = AiAgentUtilsSkillsTool.class.getDeclaredMethod(
            "apply", Parameters.class, Parameters.class, Parameters.class, Map.class,
            Context.class);

        applyMethod.setAccessible(true);

        try {
            return (ToolCallbackProvider) applyMethod.invoke(
                agentUtilsSkillsTool, inputParameters, connectionParameters, extensions, componentConnections,
                applyContext);
        } catch (java.lang.reflect.InvocationTargetException invocationTargetException) {
            Throwable cause = invocationTargetException.getCause();

            if (cause instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }

            if (cause instanceof Exception exception) {
                throw exception;
            }

            throw new RuntimeException(cause);
        }
    }

    private static ActionContext mockActionContext(String workflowId, long jobId) {
        ActionContextAware actionContextAware = mock(ActionContextAware.class);

        lenient().when(actionContextAware.getWorkflowId())
            .thenReturn(workflowId);
        lenient().when(actionContextAware.getJobId())
            .thenReturn(jobId);

        return actionContextAware;
    }

    private void whenSkillVersion(long id, byte[] zipBytes) {
        when(aiSkillFacade.getAiSkillVersionDownload(eq(id), any()))
            .thenReturn(new AiSkillVersionDownload("Skill", null, 1, zipBytes));
    }
}
