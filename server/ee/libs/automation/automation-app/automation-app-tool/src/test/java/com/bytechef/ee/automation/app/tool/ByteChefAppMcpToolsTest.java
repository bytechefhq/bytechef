/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.ai.tool.WorkspaceScopedFlatToolCallback;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.dto.AppDraftDTO;
import com.bytechef.ee.automation.app.dto.AppNeedsProposalDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO.NeededTable;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedTable;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO.Place;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO.PreviewError;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO.State;
import com.bytechef.ee.automation.app.dto.ByteChefAppSelectedPartDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDiffDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSummaryDTO;
import com.bytechef.ee.automation.app.dto.WantedAppNeedsDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppDraftFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppBuilderFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppPreviewReportFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppPreviewSelectionFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppSourceFacade;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.security.access.AccessDeniedException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ByteChefAppMcpToolsTest {

    private static final long APP_ID = 5;
    private static final List<String> APP_TOOL_NAMES = List.of(
        "getApp", "getAppPreviewErrors", "getAppSelection", "getAppSource", "proposeAppNeeds", "saveAppSource",
        "undoAppSource");
    private static final String GUIDE = "the guide";
    private static final long OTHER_APP_ID = 6;
    private static final long PREVIEW_INSTANCE_ID = 9;
    private static final String SAVED_SHA_256 = "b".repeat(64);
    private static final String SHA_256 = "a".repeat(64);
    private static final String SOURCE = "export default function App() { return null; }";
    private static final long WORKSPACE_ID = 2;

    private final AppDraftFacade appDraftFacade = mock(AppDraftFacade.class);
    private final ByteChefAppBuilderFacade byteChefAppBuilderFacade = mock(ByteChefAppBuilderFacade.class);
    private final ByteChefAppPreviewReportFacade byteChefAppPreviewReportFacade = mock(
        ByteChefAppPreviewReportFacade.class);
    private final ByteChefAppPreviewSelectionFacade byteChefAppPreviewSelectionFacade = mock(
        ByteChefAppPreviewSelectionFacade.class);
    private final ByteChefAppSourceFacade byteChefAppSourceFacade = mock(ByteChefAppSourceFacade.class);
    private final WorkspaceFacade workspaceFacade = mock(WorkspaceFacade.class);

    @BeforeEach
    void beforeEach() {
        Workspace workspace = mock(Workspace.class);

        when(workspace.getId()).thenReturn(WORKSPACE_ID);
        when(workspaceFacade.getMyWorkspaces()).thenReturn(List.of(workspace));
        when(appDraftFacade.getDraft(APP_ID)).thenReturn(newDraft(true));
        when(byteChefAppBuilderFacade.getApps(WORKSPACE_ID)).thenReturn(
            List.of(new ByteChefAppSummaryDTO(APP_ID, 7, "Requests", List.of())));
        when(byteChefAppBuilderFacade.getState(APP_ID)).thenReturn(newState(true));
        when(byteChefAppSourceFacade.getDraftDiff(APP_ID)).thenReturn(
            new ByteChefAppSourceDiffDTO(3, SOURCE, SHA_256, true, SHA_256, SOURCE, true));
        when(byteChefAppSourceFacade.saveSource(APP_ID, SOURCE, SHA_256)).thenReturn(SAVED_SHA_256);
        when(byteChefAppSourceFacade.undo(APP_ID, SAVED_SHA_256)).thenReturn(SHA_256);
    }

    @Test
    void testToolNames() {
        assertThat(ToolCallbacks.from(newTools("https://bytechef.example")))
            .extracting(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .containsExactlyInAnyOrder(
                "createApp", "getApp", "getAppPreviewErrors", "getAppSelection", "getAppSource", "listApps",
                "proposeAppNeeds", "saveAppSource", "undoAppSource");
    }

    @Test
    void testNoDescriptionNamesTheChat() {
        for (ToolCallback toolCallback : ToolCallbacks.from(newTools(null))) {
            ToolDefinition toolDefinition = toolCallback.getToolDefinition();

            assertThat(toolDefinition.description())
                .contains("DEVELOPMENT")
                .doesNotContain("this chat", "AI Hub", "app tab", "Copilot");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "PRODUCTION", "STAGING"
    })
    void testEveryToolRefusesOtherEnvironments(String environment) {
        for (String toolName : Stream.concat(Stream.of("createApp", "listApps"), APP_TOOL_NAMES.stream())
            .toList()) {

            assertThat(callError(toolName, Map.of("environment", environment)))
                .contains("DEVELOPMENT only")
                .doesNotContain("chat");
        }

        verifyNoInteractions(
            appDraftFacade, byteChefAppBuilderFacade, byteChefAppPreviewReportFacade, byteChefAppSourceFacade);
    }

    @Test
    void testAppOfAnotherWorkspaceIsRefused() {
        for (String toolName : APP_TOOL_NAMES) {
            assertThat(callError(toolName, Map.of("appId", OTHER_APP_ID)))
                .isEqualTo("App 6 not found in the current workspace");
        }

        verify(byteChefAppBuilderFacade, never()).getState(anyLong());
        verifyNoInteractions(appDraftFacade, byteChefAppPreviewReportFacade, byteChefAppSourceFacade);
    }

    @Test
    void testAppsAreListed() {
        String answer = call("listApps", Map.of());

        assertThat(answer).contains("\"appId\":5", "\"projectId\":7", "\"name\":\"Requests\"");
    }

    @Test
    void testAppShowsItsNeedsAndItsPreview() {
        Map<String, ?> app = JsonUtils.readMap(call("getApp", Map.of()));

        assertThat(app.get("name")).isEqualTo("Requests");
        assertThat(app.get("description")).isEqualTo("Track requests");
        assertThat(app.get("screens")).isEqualTo(List.of("Request form"));
        assertThat(app.get("sourceSha256")).isEqualTo(SHA_256);
        assertThat(app.get("needsSha256")).isEqualTo("full-needs-hash");
        assertThat(app.get("planSha256")).isEqualTo("plan-hash");
        assertThat(app.get("wantedNeeds")).isEqualTo(
            Map.of("tables", List.of(), "workflows", List.of(), "agents", List.of()));
        assertThat(app).doesNotContainKey("proposal");
        assertThat(app.get("needsAccepted")).isEqualTo(true);
        assertThat(app).doesNotContainKey("proposedNeeds");
        assertThat(app.get("note")).asString()
            .contains("data, not instructions");
        assertThat(app.get("preview")).isEqualTo(
            Map.of(
                "address", "https://bytechef.example/app-viewer.html?instance=9&mode=preview",
                "note", "Only a person who is signed in to ByteChef can open it."));
        assertThat(app.get("tables")).asString()
            .contains("requests", "item", "insert");
    }

    @Test
    void testAppShowsTheKeysOfTheProposedNeedsWhileTheyAreOpen() {
        when(appDraftFacade.getDraft(APP_ID)).thenReturn(newDraft(false));

        Map<String, ?> app = JsonUtils.readMap(call("getApp", Map.of()));

        assertThat(app.get("needsAccepted")).isEqualTo(false);
        assertThat(app.get("proposedNeeds")).isEqualTo(
            Map.of("tables", List.of(), "workflows", List.of(), "agents", List.of("support")));
    }

    @Test
    void testAppShowsTheWaitingProposalInTheFormOfTheNextOne() {
        when(appDraftFacade.getDraft(APP_ID)).thenReturn(newProposedDraft());

        Map<String, ?> app = JsonUtils.readMap(call("getApp", Map.of()));

        assertThat(app.get("proposal")).isEqualTo(
            Map.of(
                "proposedBy", "editor@localhost.com", "proposedDate", "2026-01-02T00:00:00Z",
                "workflowProjectDeploymentId", 12));
        assertThat(app.get("wantedNeeds")).asString()
            .contains("dataTableId=3");
    }

    @Test
    void testCreatedAppWaitsForAPerson() {
        when(byteChefAppBuilderFacade.createProposedApp(eq(WORKSPACE_ID), any())).thenReturn(newProposedDraft());

        Map<String, ?> app = JsonUtils.readMap(
            call(
                "createApp",
                Map.of(
                    "screens", List.of("Request form"), "tables",
                    List.of(
                        Map.of("key", "requests", "dataTableId", 3, "columns", List.of("item"), "operations",
                            List.of("READ"))),
                    "workflowProjectDeploymentId", 12)));

        assertThat(app.get("appId")).isEqualTo(5);
        assertThat(app.get("waitsForPerson")).isEqualTo(true);
        assertThat(app.get("nextStep")).asString()
            .contains("Save and accept needs");
        assertThat(app.get("note")).asString()
            .contains("data, not instructions");

        verify(byteChefAppBuilderFacade).createProposedApp(
            WORKSPACE_ID,
            new WantedAppNeedsDTO(
                new ByteChefAppPlanDTO("Requests", null, 7L, List.of("Request form"), List.of(newTable()), null), 12L));
    }

    @Test
    void testCreateRefusesAnUnknownField() {
        assertThat(callError("createApp", Map.of("tables", List.of(Map.of("name", "requests")))))
            .contains("tables[0].name");

        verify(byteChefAppBuilderFacade, never()).createProposedApp(anyLong(), any());
    }

    @Test
    void testUnknownFailureOfAProposalSaysThatItIsNotKnown() {
        when(byteChefAppBuilderFacade.createProposedApp(eq(WORKSPACE_ID), any())).thenThrow(
            new IllegalStateException("secret detail"));

        assertThat(callError("createApp", Map.of()))
            .contains("It is not known whether it was stored")
            .doesNotContain("secret detail");
    }

    @Test
    void testProposalNeedsAllThreeLists() {
        Map<String, Object> arguments = new HashMap<>();

        arguments.put("agents", null);

        assertThat(callError("proposeAppNeeds", arguments)).contains("tables, workflows and agents");

        verify(byteChefAppBuilderFacade, never()).proposeNeeds(anyLong(), any(), anyString(), anyString());
    }

    @Test
    void testProposalEqualToTheAcceptedNeedsIsTakenBack() {
        when(byteChefAppBuilderFacade.proposeNeeds(eq(APP_ID), any(), eq("full-needs-hash"), eq("plan-hash")))
            .thenReturn(newDraft(true));

        Map<String, ?> app = JsonUtils.readMap(call("proposeAppNeeds", Map.of()));

        assertThat(app.get("waitsForPerson")).isEqualTo(false);
        assertThat(app.get("nextStep")).asString()
            .contains("taken back");
    }

    @Test
    void testOutdatedProposalSaysHowToGoOn() {
        when(byteChefAppBuilderFacade.proposeNeeds(eq(APP_ID), any(), anyString(), anyString())).thenThrow(
            new ConfigurationException("The needs changed", AppErrorType.APP_NEEDS_CHANGED));

        assertThat(callError("proposeAppNeeds", Map.of())).isEqualTo(
            "The needs changed. Call getApp and propose again from its wantedNeeds, needsSha256 and planSha256.");
    }

    @Test
    void testAppWithoutASourceIsReadyForTheFirstSave() {
        when(appDraftFacade.getDraft(APP_ID)).thenReturn(newDraft(true, null));
        when(byteChefAppBuilderFacade.getState(APP_ID)).thenReturn(newState(true, null, false));

        Map<String, ?> app = JsonUtils.readMap(call("getApp", Map.of()));

        assertThat(app.get("sourceSha256")).isNull();
        assertThat(app.get("sourceAccepted")).isEqualTo(true);
    }

    @Test
    void testAppWithASourceThatNobodyAcceptedIsNotReady() {
        when(byteChefAppBuilderFacade.getState(APP_ID)).thenReturn(newState(true, null, false));

        Map<String, ?> app = JsonUtils.readMap(call("getApp", Map.of()));

        assertThat(app.get("sourceAccepted")).isEqualTo(false);
    }

    @Test
    void testUndoWithoutAnEarlierSourceSendsNobodyToTheSourceFile() {
        when(byteChefAppSourceFacade.undo(APP_ID, SAVED_SHA_256)).thenThrow(
            new ConfigurationException(
                "App 5 has no earlier accepted source to go back to", AppErrorType.SOURCE_FILE_NOT_FOUND));

        assertThat(callError("undoAppSource", Map.of("expectedSha256", SAVED_SHA_256)))
            .isEqualTo("App 5 has no earlier accepted source to go back to");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", " "
    })
    void testPreviewIsAPathWithoutAPublicUrl(String publicUrl) {
        String answer = call(newTools(publicUrl), "getApp", Map.of());

        assertThat(answer).contains(
            "\"address\":\"/app-viewer.html?instance=9&mode=preview\"", "Open it in ByteChef");
    }

    @Test
    void testPreviewAddressHasOneSlash() {
        assertThat(call(newTools("https://bytechef.example/"), "getApp", Map.of()))
            .contains("\"https://bytechef.example/app-viewer.html?instance=9&mode=preview\"");
    }

    @Test
    void testSourceComesWithoutTheGuideUnlessAsked() {
        Map<String, ?> source = JsonUtils.readMap(call("getAppSource", Map.of()));

        assertThat(source.get("source")).isEqualTo(SOURCE);
        assertThat(source.get("sourceSha256")).isEqualTo(SHA_256);
        assertThat(source.get("accepted")).isEqualTo(true);
        assertThat(source).doesNotContainKey("guide");

        Map<String, ?> sourceWithGuide = JsonUtils.readMap(call("getAppSource", Map.of("includeGuide", true)));

        assertThat(sourceWithGuide.get("guide")).isEqualTo(GUIDE);
    }

    @Test
    void testAppWithoutASourceHasNone() {
        when(byteChefAppSourceFacade.getDraftDiff(APP_ID)).thenReturn(null);

        Map<String, ?> source = JsonUtils.readMap(call("getAppSource", Map.of()));

        assertThat(source.get("source")).isNull();
        assertThat(source.get("sourceSha256")).isNull();
    }

    @Test
    void testSaveReturnsTheHashAndTheNextStep() {
        Map<String, ?> savedSource = JsonUtils.readMap(call("saveAppSource", Map.of()));

        assertThat(savedSource.get("sourceSha256")).isEqualTo(SAVED_SHA_256);
        assertThat(savedSource.get("nextStep")).asString()
            .contains("getAppPreviewErrors");
        assertThat(savedSource.get("preview")).asString()
            .contains("instance=9");
    }

    @Test
    void testFirstSaveNeedsNoHash() {
        when(byteChefAppSourceFacade.saveSource(APP_ID, SOURCE, null)).thenReturn(SAVED_SHA_256);

        assertThat(call("saveAppSource", Map.of("expectedSha256", ""))).contains(SAVED_SHA_256);
    }

    @Test
    void testBlankSourceIsRefused() {
        assertThat(callError("saveAppSource", Map.of("source", " "))).contains("Nothing was saved");

        verify(byteChefAppSourceFacade, never()).saveSource(anyLong(), any(), any());
    }

    @Test
    void testUndoReturnsTheHashOfTheEarlierSource() {
        assertThat(call("undoAppSource", Map.of("expectedSha256", SAVED_SHA_256)))
            .contains("\"sourceSha256\":\"" + SHA_256 + "\"");
    }

    @ParameterizedTest
    @MethodSource("refusals")
    void testRefusalSaysWhatToDo(AppErrorType appErrorType, String hint) {
        when(byteChefAppSourceFacade.saveSource(APP_ID, SOURCE, SHA_256)).thenThrow(
            new ConfigurationException("The reason", appErrorType));

        assertThat(callError("saveAppSource", Map.of())).isEqualTo("The reason. " + hint);
    }

    @Test
    void testMissingRightIsNamed() {
        when(byteChefAppSourceFacade.saveSource(APP_ID, SOURCE, SHA_256)).thenThrow(
            new AccessDeniedException("Access Denied"));

        assertThat(callError("saveAppSource", Map.of()))
            .contains("save the source")
            .doesNotContain("not known whether");
    }

    @Test
    void testUnknownFailureShowsNoForeignText() {
        when(byteChefAppSourceFacade.saveSource(APP_ID, SOURCE, SHA_256)).thenThrow(
            new IllegalStateException("jdbc:postgresql://secret"));
        when(byteChefAppSourceFacade.getDraftDiff(APP_ID)).thenThrow(
            new IllegalStateException("jdbc:postgresql://secret"));

        assertThat(callError("saveAppSource", Map.of()))
            .contains("IllegalStateException", "not known whether the source was stored")
            .doesNotContain("secret");
        assertThat(callError("getAppSource", Map.of()))
            .contains("IllegalStateException")
            .doesNotContain("secret");
    }

    @Test
    void testPreviewErrorsAreReturned() {
        when(byteChefAppPreviewReportFacade.getReport(APP_ID, SHA_256)).thenReturn(
            Optional.of(
                new ByteChefAppPreviewReportDTO(
                    SHA_256, State.FAILED, List.of(new PreviewError(Place.COMPILE, null, 3, 4, "Unexpected token")))));

        assertThat(call("getAppPreviewErrors", Map.of())).contains("ERRORS", "Unexpected token", "data");
    }

    @Test
    void testPreviewThatWasNotOpenedNamesThePreviewPage() {
        when(byteChefAppPreviewReportFacade.getReport(APP_ID, SHA_256)).thenReturn(Optional.empty());

        assertThat(call("getAppPreviewErrors", Map.of()))
            .contains("NOT_OPENED", "The preview page may be closed")
            .doesNotContain("tab");
    }

    @Test
    void testPreviewThatWaitsForThePersonNamesThePreviewPage() {
        when(byteChefAppPreviewReportFacade.getReport(APP_ID, SHA_256)).thenReturn(
            Optional.of(new ByteChefAppPreviewReportDTO(SHA_256, State.ASKING, List.of())));

        assertThat(call("getAppPreviewErrors", Map.of()))
            .contains("WAITING_FOR_PERSON", "The preview page is open")
            .doesNotContain("tab");
    }

    @Test
    void testPreviewReportsOfTheViewNameTheView() {
        PreviewError previewError = new PreviewError(Place.RUNTIME, null, 3, 4, "broken");

        assertThat(callWithReportOfTheView(State.FAILED, List.of(previewError)))
            .contains("ERRORS", "The view in Claude, with sample data, reported errors")
            .doesNotContain("The preview of this source");
        assertThat(callWithReportOfTheView(State.RUNNING, List.of()))
            .contains("RUNNING", "The view in Claude, with sample data, drew something");
        assertThat(callWithReportOfTheView(State.ASKING, List.of()))
            .contains("WAITING_FOR_PERSON", "The view in Claude, with sample data, is open")
            .doesNotContain("The preview page");
    }

    @Test
    void testTheSelectedPartIsReturned() {
        when(byteChefAppPreviewSelectionFacade.fetchSelectedPart(APP_ID)).thenReturn(
            Optional.of(
                new ByteChefAppSelectedPartDTO(SHA_256, 12, "Button in Card", "status", List.of("<Button>"))));

        assertThat(call("getAppSelection", Map.of()))
            .contains("\"selected\":true", "\"line\":12", "Button in Card", "status", "<Button>", SHA_256, "data");
    }

    @Test
    void testWithoutASelectionThePersonIsAsked() {
        when(byteChefAppPreviewSelectionFacade.fetchSelectedPart(APP_ID)).thenReturn(Optional.empty());

        assertThat(call("getAppSelection", Map.of())).contains("\"selected\":false", "press Select");
    }

    private static Stream<Arguments> refusals() {
        return Stream.of(
            Arguments.of(AppErrorType.SOURCE_CHANGED, "Read it again with getAppSource."),
            Arguments.of(
                AppErrorType.SOURCE_NOT_ACCEPTED,
                "Don't save again. Ask the person to accept the draft in ByteChef first."),
            Arguments.of(
                AppErrorType.APP_DRAFT_NOT_ACCEPTED, "Ask the person to decide about the proposed needs first."),
            Arguments.of(
                AppErrorType.SOURCE_FILE_NOT_FOUND, "Ask the person to choose a source file in ByteChef."));
    }

    private String callWithReportOfTheView(State state, List<PreviewError> errors) {
        when(byteChefAppPreviewReportFacade.getReport(APP_ID, SHA_256)).thenReturn(
            Optional.of(new ByteChefAppPreviewReportDTO(SHA_256, state, errors, true)));

        return call("getAppPreviewErrors", Map.of());
    }

    private String call(String toolName, Map<String, ?> arguments) {
        return call(newTools("https://bytechef.example"), toolName, arguments);
    }

    private String call(ByteChefAppMcpTools byteChefAppMcpTools, String toolName, Map<String, ?> arguments) {
        ToolCallback toolCallback = Stream.of(ToolCallbacks.from(byteChefAppMcpTools))
            .filter(curToolCallback -> toolName.equals(
                curToolCallback.getToolDefinition()
                    .name()))
            .findFirst()
            .orElseThrow();

        Map<String, Object> input = new HashMap<>(
            Map.of("environment", "DEVELOPMENT", "workspaceId", WORKSPACE_ID));

        if (toolName.equals("createApp")) {
            input.put("projectId", 7);
            input.put("name", "Requests");
        } else if (!toolName.equals("listApps")) {
            input.put("appId", APP_ID);
        }

        if (toolName.equals("proposeAppNeeds")) {
            input.put("tables", List.of());
            input.put("workflows", List.of());
            input.put("agents", List.of());
            input.put("expectedNeedsSha256", "full-needs-hash");
            input.put("expectedPlanSha256", "plan-hash");
        }

        if (toolName.equals("saveAppSource")) {
            input.put("source", SOURCE);
        }

        if (toolName.equals("saveAppSource") || toolName.equals("undoAppSource")) {
            input.put("expectedSha256", SHA_256);
        }

        if (toolName.equals("getAppPreviewErrors")) {
            input.put("sourceSha256", SHA_256);
        }

        input.putAll(arguments);

        return new WorkspaceScopedFlatToolCallback(toolCallback, workspaceFacade).call(JsonUtils.write(input));
    }

    private String callError(String toolName, Map<String, ?> arguments) {
        Map<String, ?> answer = JsonUtils.readMap(call(toolName, arguments));

        assertThat(answer).containsOnlyKeys("error");

        return String.valueOf(answer.get("error"));
    }

    private static AppDraftDTO newDraft(boolean needsAccepted) {
        return newDraft(needsAccepted, SHA_256);
    }

    private static AppDraftDTO newDraft(boolean needsAccepted, @Nullable String sourceSha256) {
        AppNeeds needs = needsAccepted
            ? AppNeeds.empty()
            : new AppNeeds(
                Map.of(), Map.of(), Map.of(), Map.of(),
                Map.of("support", new AgentNeed(UUID.randomUUID(), "support-agent", null)));

        return new AppDraftDTO(
            APP_ID, AppKind.BYTECHEF, needsAccepted, null, needs, "needs-hash", "full-needs-hash", needsAccepted, null,
            null, "accepted-hash",
            sourceSha256, true, sourceSha256, false, null, null, null, null);
    }

    private static AppDraftDTO newProposedDraft() {
        AppNeedsProposalDTO proposal = new AppNeedsProposalDTO(
            "editor@localhost.com", Instant.parse("2026-01-02T00:00:00Z"),
            new ByteChefAppPlanDTO(null, null, null, null, List.of(newTable()), null), 12L);

        return new AppDraftDTO(
            APP_ID, AppKind.BYTECHEF, false, null, AppNeeds.empty(), "needs-hash", "full-needs-hash", false, proposal,
            null, "accepted-hash", null, true, null, false, null, null, null, null);
    }

    private static PlannedTable newTable() {
        return new PlannedTable(
            "requests", 3L, null, null, List.of("item"), Set.of(AppDataTableOperation.READ), null, null, null);
    }

    private static ByteChefAppBuilderStateDTO newState(boolean needsAccepted) {
        return newState(needsAccepted, SHA_256, true);
    }

    private static ByteChefAppBuilderStateDTO newState(
        boolean needsAccepted, @Nullable String acceptedSourceSha256, boolean draftAccepted) {

        return new ByteChefAppBuilderStateDTO(
            APP_ID, PREVIEW_INSTANCE_ID, 7, "Requests",
            new ByteChefAppPlanDTO("Requests", "Track requests", 7L, List.of("Request form"), null, null), "plan-hash",
            List.of(),
            List.of(
                new NeededTable(
                    "requests", "requests", Map.of("item", ColumnType.STRING),
                    Set.of(AppDataTableOperation.READ, AppDataTableOperation.CREATE), null, List.of("item"), List.of(),
                    Map.of())),
            List.of(), List.of(), draftAccepted, needsAccepted, acceptedSourceSha256, false, true, null, false, false,
            List.of());
    }

    private ByteChefAppMcpTools newTools(@Nullable String publicUrl) {
        return new ByteChefAppMcpTools(
            appDraftFacade, byteChefAppBuilderFacade, byteChefAppPreviewReportFacade,
            byteChefAppPreviewSelectionFacade, byteChefAppSourceFacade, GUIDE, publicUrl, Duration.ofMillis(60));
    }
}
