/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Approval;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Block;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Kind;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Source;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.State;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Tool;
import com.bytechef.ee.automation.app.dto.AppDraftDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO.NeededAgent;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO.NeededTable;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO.NeededWorkflow;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedWorkflow;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDiffDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppDraftFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppBuilderFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppSourceFacade;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.tool.ByteChefAppUiSourceTools.AppContext;
import com.bytechef.ee.automation.app.tool.ByteChefAppUiSourceTools.AppContextAgent;
import com.bytechef.ee.automation.app.tool.ByteChefAppUiSourceTools.AppContextAgentStatus;
import com.bytechef.ee.automation.app.tool.ByteChefAppUiSourceTools.AppContextColumn;
import com.bytechef.ee.automation.app.tool.ByteChefAppUiSourceTools.AppContextLink;
import com.bytechef.ee.automation.app.tool.ByteChefAppUiSourceTools.AppContextTable;
import com.bytechef.ee.automation.app.tool.ByteChefAppUiSourceTools.AppContextWorkflow;
import com.bytechef.ee.automation.app.tool.ByteChefAppUiSourceTools.AppContextWorkflow.Status;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.ErrorType;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ByteChefAppUiSourceToolsTest {

    private static final long APP_ID = 5;
    private static final String INPUT_SCHEMA = "{\"type\":\"object\",\"properties\":{\"id\":{\"type\":\"string\"}}}";
    private static final String OUTPUT_SCHEMA = "{\"type\":\"object\"}";
    private static final String SHA_256 = "a".repeat(64);
    private static final String SAVED_SHA_256 = "b".repeat(64);
    private static final String SOURCE = "export default function App() { return <Page title=\"Requests\" />; }";

    private final AppDraftFacade appDraftFacade = mock(AppDraftFacade.class);
    private final ByteChefAppBuilderFacade byteChefAppBuilderFacade = mock(ByteChefAppBuilderFacade.class);
    private final ByteChefAppSourceFacade byteChefAppSourceFacade = mock(ByteChefAppSourceFacade.class);
    private final ByteChefAppUiSourceTools byteChefAppUiSourceTools = new ByteChefAppUiSourceTools(
        appDraftFacade, byteChefAppBuilderFacade, byteChefAppSourceFacade);

    @BeforeEach
    void beforeEach() {
        when(appDraftFacade.getDraft(APP_ID)).thenReturn(newDraft(SHA_256, true));
        when(byteChefAppBuilderFacade.getState(APP_ID)).thenReturn(newState(SHA_256));
        when(byteChefAppSourceFacade.getDraftDiff(APP_ID)).thenReturn(newDiff(SOURCE, true));
    }

    @Test
    void testToolsTakeNoAppId() {
        ToolCallback[] toolCallbacks = ToolCallbacks.from(byteChefAppUiSourceTools);

        assertThat(toolCallbacks).extracting(toolCallback -> toolCallback.getToolDefinition()
            .name())
            .containsExactlyInAnyOrder("getAppContext", "saveAppSource");

        for (ToolCallback toolCallback : toolCallbacks) {
            ToolDefinition toolDefinition = toolCallback.getToolDefinition();

            assertThat(toolDefinition.inputSchema()).doesNotContainIgnoringCase("appId");
        }
    }

    @Test
    void testExpectedSha256IsOptional() {
        ToolDefinition toolDefinition = getToolCallback("saveAppSource").getToolDefinition();

        Map<String, ?> inputSchema = JsonUtils.readMap(toolDefinition.inputSchema());

        assertThat(inputSchema.get("required")).isEqualTo(List.of("source"));
    }

    @Test
    void testGetAppContextSaysWhatSummariesNeed() {
        ToolDefinition toolDefinition = getToolCallback("getAppContext").getToolDefinition();

        assertThat(toolDefinition.description()).contains("useSummary needs rows, the operation READ");
    }

    @Test
    void testGetAppContextReturnsTheSourceAndItsHash() {
        AppContext appContext = byteChefAppUiSourceTools.getAppContext(newToolContext());

        assertThat(appContext.name()).isEqualTo("Requests");
        assertThat(appContext.description()).isEqualTo("Track requests");
        assertThat(appContext.screens()).containsExactly("Request form");
        assertThat(appContext.currentSource()).isEqualTo(SOURCE);
        assertThat(appContext.sourceSha256()).isEqualTo(SHA_256);
    }

    @Test
    void testGetAppContextNamesColumnsAsTheRunningAppSeesThem() {
        AppContext appContext = byteChefAppUiSourceTools.getAppContext(newToolContext());

        assertThat(appContext.tables()).containsExactly(
            new AppContextTable(
                "audit", List.of(new AppContextColumn("note", ColumnType.STRING, false, true)),
                List.of("insert"), null, List.of()),
            new AppContextTable(
                "requests",
                List.of(
                    new AppContextColumn("createdat", ColumnType.DATE_TIME, true, false),
                    new AppContextColumn("item", ColumnType.STRING, true, true),
                    new AppContextColumn("requester", ColumnType.STRING, true, false),
                    new AppContextColumn("customer", ColumnType.LINK, true, true)),
                List.of("rows", "insert"), "requester",
                List.of(
                    new AppContextLink(
                        "customer", "customers",
                        Map.of("name", ColumnType.STRING, "visits", ColumnType.NUMBER), "name", true))));
    }

    @Test
    void testGetAppContextMarksNoColumnWritableWhenTheAppMayNotWrite() {
        NeededTable neededTable = new NeededTable(
            "requests", "requests", Map.of("item", ColumnType.STRING), Set.of(AppDataTableOperation.READ), null,
            List.of("item"), List.of(), Map.of());

        when(byteChefAppBuilderFacade.getState(APP_ID)).thenReturn(
            new ByteChefAppBuilderStateDTO(
                APP_ID, 9, 7, "Requests",
                new ByteChefAppPlanDTO("Requests", null, 7L, null, null, null), "plan-hash", List.of(),
                List.of(neededTable),
                List.of(), List.of(), true, true, SHA_256,
                false, false, null, false, false, List.of()));

        AppContext appContext = byteChefAppUiSourceTools.getAppContext(newToolContext());

        assertThat(appContext.tables()).flatExtracting(AppContextTable::columns)
            .containsExactly(new AppContextColumn("item", ColumnType.STRING, true, false));
    }

    @Test
    void testGetAppContextNamesOperationsAsTheGuideDoes() {
        NeededTable neededTable = new NeededTable(
            "requests", "requests", Map.of("item", ColumnType.STRING), Set.of(AppDataTableOperation.values()), null,
            List.of("item"), List.of(), Map.of());

        when(byteChefAppBuilderFacade.getState(APP_ID)).thenReturn(
            new ByteChefAppBuilderStateDTO(
                APP_ID, 9, 7, "Requests",
                new ByteChefAppPlanDTO("Requests", null, 7L, null, null, null), "plan-hash", List.of(),
                List.of(neededTable),
                List.of(), List.of(), true, true, SHA_256,
                false, false, null, false, false, List.of()));

        AppContext appContext = byteChefAppUiSourceTools.getAppContext(newToolContext());

        assertThat(appContext.tables()).flatExtracting(AppContextTable::operations)
            .containsExactly("rows", "insert", "update", "remove");
        assertThat(appContext.workflowsDeployed()).isNull();
    }

    @Test
    void testGetAppContextTellsWhichWorkflowsCannotBeCalledYet() {
        AppContext appContext = byteChefAppUiSourceTools.getAppContext(newToolContext());

        assertThat(appContext.workflows()).containsExactly(
            new AppContextWorkflow("approve", "Approve", "Approve a request", Status.READY, INPUT_SCHEMA,
                OUTPUT_SCHEMA),
            new AppContextWorkflow("broken", null, null, Status.UNAVAILABLE, null, null),
            new AppContextWorkflow("notify", null, "Notify the requester", Status.PLANNED, null, null));
    }

    @Test
    void testGetAppContextOfAnAppWithoutAgentsHasNone() {
        AppContext appContext = byteChefAppUiSourceTools.getAppContext(newToolContext());

        assertThat(appContext.agents()).isEmpty();
    }

    @Test
    void testGetAppContextTellsWhichAgentsAChatCanUse() {
        AppContext appContext = getAppContext(
            new NeededAgent("ready", newAbilities(Source.DEPLOYED, true, false)),
            new NeededAgent("draft", newAbilities(Source.DRAFT, false, false)),
            new NeededAgent("other", newAbilities(Source.PUBLISHED, false, false)),
            new NeededAgent("gone", AppAgentAbilitiesDTO.unavailable("Gone")),
            new NeededAgent("hidden", AppAgentAbilitiesDTO.hidden("Secret")),
            new NeededAgent("unread", AppAgentAbilitiesDTO.unreadable("Unread")));

        assertThat(appContext.agents()).containsExactly(
            new AppContextAgent("ready", "Helper", AppContextAgentStatus.READY, true, false),
            new AppContextAgent("draft", "Helper", AppContextAgentStatus.NOT_DEPLOYED, false, false),
            new AppContextAgent("other", "Helper", AppContextAgentStatus.NOT_CONFIRMED, false, false),
            new AppContextAgent("gone", "Gone", AppContextAgentStatus.UNAVAILABLE, false, true),
            new AppContextAgent("hidden", null, AppContextAgentStatus.UNAVAILABLE, false, true),
            new AppContextAgent("unread", "Unread", AppContextAgentStatus.UNAVAILABLE, false, true));
    }

    @Test
    void testGetAppContextTellsWhichAgentsMayPause() {
        AppContext appContext = getAppContext(
            new NeededAgent("asks", newAbilities(Source.DEPLOYED, false, true)),
            new NeededAgent(
                "gate", newAbilities(newAgentTool(Kind.TOOL, Approval.MAY_ASK, null, State.AVAILABLE))),
            new NeededAgent(
                "nested", newAbilities(
                    newAgentTool(Kind.AGENT, Approval.NONE, null, State.AVAILABLE),
                    newAgentTool(Kind.TOOL, Approval.ASKS, "Sales", State.AVAILABLE))),
            new NeededAgent(
                "covered", newAbilities(newAgentTool(Kind.AGENT, Approval.NONE, null, State.HIDDEN))),
            new NeededAgent(
                "free", newAbilities(newAgentTool(Kind.TOOL, Approval.NONE, null, State.AVAILABLE))));

        assertThat(appContext.agents()).extracting(AppContextAgent::key, AppContextAgent::mayPause)
            .containsExactly(
                tuple("asks", true), tuple("gate", true), tuple("nested", true), tuple("covered", true),
                tuple("free", false));
    }

    @Test
    void testGetAppContextNamesNoToolOfAnAgent() {
        AppContext appContext = getAppContext(
            new NeededAgent(
                "gate", newAbilities(newAgentTool(Kind.TOOL, Approval.ASKS, null, State.AVAILABLE))));

        assertThat(JsonUtils.write(appContext.agents())).doesNotContain("sendMessage", "Send a message", "slack");
    }

    @Test
    void testGetAppContextOfANewAppHasNoSource() {
        when(appDraftFacade.getDraft(APP_ID)).thenReturn(newDraft(null, true));
        when(byteChefAppBuilderFacade.getState(APP_ID)).thenReturn(newState(null));
        when(byteChefAppSourceFacade.getDraftDiff(APP_ID)).thenReturn(null);

        AppContext appContext = byteChefAppUiSourceTools.getAppContext(newToolContext());

        assertThat(appContext.currentSource()).isNull();
        assertThat(appContext.sourceSha256()).isNull();
        assertThat(getToolCallback("getAppContext").call("{}", newToolContext()))
            .contains("\"currentSource\":null", "\"sourceSha256\":null");
    }

    @Test
    void testGetAppContextRefusesAnAppWhoseFileIsGone() {
        when(byteChefAppSourceFacade.getDraftDiff(APP_ID)).thenReturn(null);

        assertThatThrownBy(() -> byteChefAppUiSourceTools.getAppContext(newToolContext()))
            .hasMessageContaining("can't be read");
    }

    @Test
    void testGetAppContextRefusesNeedsNobodyAccepted() {
        when(appDraftFacade.getDraft(APP_ID)).thenReturn(newDraft(SHA_256, false));

        assertThatThrownBy(() -> byteChefAppUiSourceTools.getAppContext(newToolContext()))
            .hasMessageContaining("tables and workflows")
            .hasMessageContaining("click Accept there");
    }

    @Test
    void testGetAppContextDoesNotCutTheLargestSource() {
        String source = "x".repeat(262144);

        when(byteChefAppSourceFacade.getDraftDiff(APP_ID)).thenReturn(newDiff(source, true));

        assertThat(getToolCallback("getAppContext").call("{}", newToolContext())).contains(source);
    }

    @Test
    void testGetAppContextRefusesADraftNobodyAccepted() {
        when(byteChefAppSourceFacade.getDraftDiff(APP_ID)).thenReturn(newDiff(SOURCE, false));

        assertThatThrownBy(() -> byteChefAppUiSourceTools.getAppContext(newToolContext()))
            .hasMessageContaining("click Accept there");
    }

    @Test
    void testSaveAppSourceSavesTheAppOfTheContext() {
        when(byteChefAppSourceFacade.saveSource(APP_ID, SOURCE, SHA_256)).thenReturn(SAVED_SHA_256);

        String answer = getToolCallback("saveAppSource").call(
            JsonUtils.write(Map.of("appId", 99, "source", SOURCE, "expectedSha256", SHA_256)), newToolContext());

        assertThat(JsonUtils.readMap(answer)).isEqualTo(Map.of("sourceSha256", SAVED_SHA_256));

        verify(byteChefAppSourceFacade).saveSource(APP_ID, SOURCE, SHA_256);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"source\":\"x\"}", "{\"source\":\"x\",\"expectedSha256\":null}", "{\"source\":\"x\",\"expectedSha256\":\"\"}"
    })
    void testSaveAppSourceOfANewAppExpectsNoHash(String toolInput) {
        when(byteChefAppSourceFacade.saveSource(APP_ID, "x", null)).thenReturn(SAVED_SHA_256);

        getToolCallback("saveAppSource").call(toolInput, newToolContext());

        verify(byteChefAppSourceFacade).saveSource(APP_ID, "x", null);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{}", "{\"source\":null}", "{\"source\":\" \\n\"}"
    })
    void testSaveAppSourceWithoutASourceIsRefused(String toolInput) {
        ToolCallback toolCallback = getToolCallback("saveAppSource");

        assertThatThrownBy(() -> toolCallback.call(toolInput, newToolContext()))
            .hasMessageContaining("source is required");

        verify(byteChefAppSourceFacade, never()).saveSource(anyLong(), any(), any());
    }

    @Test
    void testAChangedSourceSendsTheSpecialistBackToGetAppContext() {
        failSave("The source of app 5 changed since it was read", AppErrorType.SOURCE_CHANGED);

        assertThatThrownBy(() -> byteChefAppUiSourceTools.saveAppSource(SOURCE, SHA_256, newToolContext()))
            .hasMessageContaining("changed since it was read")
            .hasMessageContaining("Call getAppContext again");
    }

    @Test
    void testADeletedSourceFileTellsTheSpecialistToStop() {
        failSave("The source file of app 5 was deleted, so nothing was saved", AppErrorType.SOURCE_FILE_NOT_FOUND);

        assertThatThrownBy(() -> byteChefAppUiSourceTools.saveAppSource(SOURCE, SHA_256, newToolContext()))
            .hasMessageContaining("was deleted")
            .hasMessageContaining("Don't save again");
    }

    @Test
    void testATooLargeSourceKeepsItsMessage() {
        failSave("The source is larger than 262144 bytes", AppErrorType.SOURCE_TOO_LARGE);

        assertThatThrownBy(() -> byteChefAppUiSourceTools.saveAppSource(SOURCE, SHA_256, newToolContext()))
            .hasMessage("The source is larger than 262144 bytes");
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        true, false
    })
    void testARefusalOnlyAPersonCanLiftTellsTheSpecialistToStop(boolean sourceNotAccepted) {
        failSave("Not accepted", sourceNotAccepted
            ? AppErrorType.SOURCE_NOT_ACCEPTED : AppErrorType.APP_DRAFT_NOT_ACCEPTED);

        assertThatThrownBy(() -> byteChefAppUiSourceTools.saveAppSource(SOURCE, SHA_256, newToolContext()))
            .hasMessageContaining("Not accepted")
            .hasMessageContaining("Don't save again");
    }

    @Test
    void testToolsRefuseAContextWithoutAnApp() {
        ToolContext toolContext = new ToolContext(newInvocationContext());

        assertThatThrownBy(() -> byteChefAppUiSourceTools.getAppContext(toolContext)).hasMessageContaining("app");
        assertThatThrownBy(() -> byteChefAppUiSourceTools.saveAppSource(SOURCE, SHA_256, toolContext))
            .hasMessageContaining("app");

        verify(byteChefAppBuilderFacade, never()).getState(anyLong());
        verify(byteChefAppSourceFacade, never()).saveSource(anyLong(), anyString(), any());
    }

    private void failSave(String message, ErrorType errorType) {
        when(byteChefAppSourceFacade.saveSource(APP_ID, SOURCE, SHA_256))
            .thenThrow(new ConfigurationException(message, errorType));
    }

    private ToolCallback getToolCallback(String name) {
        return Stream.of(ToolCallbacks.from(byteChefAppUiSourceTools))
            .filter(toolCallback -> name.equals(toolCallback.getToolDefinition()
                .name()))
            .findFirst()
            .orElseThrow();
    }

    private static ByteChefAppSourceDiffDTO newDiff(String source, boolean accepted) {
        return new ByteChefAppSourceDiffDTO(
            8, source, accepted ? SHA_256 : "c".repeat(64), accepted, SHA_256, source, true);
    }

    private static AppDraftDTO newDraft(@Nullable String acceptedSha256, boolean needsAccepted) {
        return new AppDraftDTO(
            APP_ID, AppKind.BYTECHEF, needsAccepted, null, AppNeeds.empty(), "n".repeat(64), "f".repeat(64),
            needsAccepted, null, null,
            "a".repeat(64),
            acceptedSha256, acceptedSha256 != null, acceptedSha256, false, null, null, null, null);
    }

    private static Map<String, Object> newInvocationContext() {
        return AgentToolInvocationContext.builder()
            .environmentId((long) Environment.DEVELOPMENT.ordinal())
            .workspaceId(2L)
            .build()
            .toToolContext();
    }

    private static ByteChefAppBuilderStateDTO newState(@Nullable String acceptedSourceSha256) {
        Map<String, ColumnType> columns = new LinkedHashMap<>();

        columns.put("createdAt", ColumnType.DATE_TIME);
        columns.put("item", ColumnType.STRING);
        columns.put("Requester", ColumnType.STRING);
        columns.put("Customer", ColumnType.LINK);

        ByteChefAppPlanDTO plan = new ByteChefAppPlanDTO(
            "Requests", "Track requests", 7L, List.of("Request form"), List.of(),
            List.of(
                new PlannedWorkflow("approve", "Approve a request", null, null),
                new PlannedWorkflow("notify", "Notify the requester", null, null)));

        return new ByteChefAppBuilderStateDTO(
            APP_ID, 9, 7, "Requests", plan, "plan-hash", List.of("notify"),
            List.of(
                new NeededTable(
                    "audit", "audit", Map.of("note", ColumnType.STRING), Set.of(AppDataTableOperation.CREATE), null,
                    List.of("note"), List.of(), Map.of()),
                new NeededTable(
                    "requests", "requests", columns,
                    Set.of(AppDataTableOperation.CREATE, AppDataTableOperation.READ), "Requester",
                    List.of("Item", "Customer"),
                    List.of("createdAt"),
                    Map.of(
                        "Customer",
                        new LinkNeed(
                            "customers", Map.of("Name", ColumnType.STRING, "visits", ColumnType.NUMBER), "Name")))),
            List.of(
                new NeededWorkflow("approve", "Approve", INPUT_SCHEMA, OUTPUT_SCHEMA),
                new NeededWorkflow("broken", null, null, null)),
            List.of(), acceptedSourceSha256 != null, true, acceptedSourceSha256, false, false, false, false,
            false, List.of());
    }

    private AppContext getAppContext(NeededAgent... neededAgents) {
        when(byteChefAppBuilderFacade.getState(APP_ID)).thenReturn(
            new ByteChefAppBuilderStateDTO(
                APP_ID, 9, 7, "Requests", new ByteChefAppPlanDTO("Requests", null, 7L, null, null, null), "plan-hash",
                List.of(), List.of(), List.of(), List.of(), true, true, SHA_256, false, false, null, false, false,
                List.of(neededAgents)));

        return byteChefAppUiSourceTools.getAppContext(newToolContext());
    }

    private static AppAgentAbilitiesDTO newAbilities(Source source, boolean chatMemory, boolean mayAskByItself) {
        return new AppAgentAbilitiesDTO(
            State.AVAILABLE, source, "Helper", chatMemory, mayAskByItself, false, true, List.of());
    }

    private static AppAgentAbilitiesDTO newAbilities(Tool... tools) {
        return new AppAgentAbilitiesDTO(
            State.AVAILABLE, Source.DEPLOYED, "Helper", false, false, false, true, List.of(tools));
    }

    private static Tool newAgentTool(Kind kind, Approval approval, @Nullable String viaAgent, State state) {
        return new Tool(
            kind, "Send a message", "slack", "sendMessage", approval, Block.NEVER, viaAgent, viaAgent == null ? 0 : 1,
            state);
    }

    private static ToolContext newToolContext() {
        Map<String, Object> context = new HashMap<>(newInvocationContext());

        context.put("bytechef.agentTool.byteChefAppId", APP_ID);
        context.put("bytechef.agentTool.byteChefAppUiRun", new ByteChefAppUiRun(SHA_256));

        return new ToolContext(context);
    }
}
