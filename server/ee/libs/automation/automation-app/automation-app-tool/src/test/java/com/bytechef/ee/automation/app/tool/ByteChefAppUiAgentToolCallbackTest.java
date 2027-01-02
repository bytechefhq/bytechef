/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ai.agent.ChatModelUnavailableException;
import com.bytechef.ai.agent.tool.AgentType;
import com.bytechef.ai.agent.tool.AgentTypeProvider;
import com.bytechef.ai.agent.tool.CurrentAgentContext;
import com.bytechef.ai.agent.tool.CurrentAgentContext.AgentBinding;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.catalog.AgentToolContributor;
import com.bytechef.ai.tool.catalog.AgentToolDefinition;
import com.bytechef.ai.tool.catalog.AgentToolVariant;
import com.bytechef.ai.tool.catalog.SubAgentChatModelResolver;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.dto.AppDraftDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSelectedPartDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDiffDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSummaryDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppDraftFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppBuilderFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppPreviewSelectionFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppSourceFacade;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.tool.config.ByteChefAppUiAgentToolContributorConfiguration;
import com.bytechef.ee.automation.app.util.AppHashes;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.AssistantMessage.ToolCall;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.access.AccessDeniedException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ByteChefAppUiAgentToolCallbackTest {

    private static final long APP_ID = 5;
    private static final long OTHER_APP_ID = 6;
    private static final String SHA_256 = "a".repeat(64);
    private static final String SAVED_SHA_256 = "b".repeat(64);
    private static final String FOREIGN_SHA_256 = "f".repeat(64);
    private static final String ORIGINAL_SOURCE = "export default function App() { return <Page />; }";
    private static final String SOURCE = "export default function App() { return null; }";
    private static final String NOTHING_SAVED =
        "Nothing was saved in this run, so the app's source is unchanged by it.";
    private static final String SAME_AS_BEFORE =
        "The last save of this run holds the same source as before the run, so the run changed nothing.";
    private static final String SOURCE_CHANGED_REASON =
        " The reason the specialist got for its last failed save: \"The source of app 5 changed since it was read\".";
    private static final long WORKSPACE_ID = 2;

    private final AppDraftFacade appDraftFacade = mock(AppDraftFacade.class);
    private final ByteChefAppBuilderFacade byteChefAppBuilderFacade = mock(ByteChefAppBuilderFacade.class);
    private final ByteChefAppPreviewSelectionFacade byteChefAppPreviewSelectionFacade = mock(
        ByteChefAppPreviewSelectionFacade.class);
    private final ByteChefAppSourceFacade byteChefAppSourceFacade = mock(ByteChefAppSourceFacade.class);
    private final ScriptedChatModel chatModel = new ScriptedChatModel();
    private final SubAgentChatModelResolver chatModelResolver = mock(SubAgentChatModelResolver.class);
    private final InMemoryToolChangeConsents toolChangeConsents = new InMemoryToolChangeConsents();

    private @Nullable String acceptedSha256 = SHA_256;
    private boolean draftReadable = true;
    private boolean needsAccepted = true;

    @BeforeEach
    void beforeEach() {
        when(byteChefAppBuilderFacade.getApps(WORKSPACE_ID)).thenReturn(
            List.of(new ByteChefAppSummaryDTO(APP_ID, 7, "Requests", List.of())));
        when(appDraftFacade.getDraft(APP_ID)).thenAnswer(invocation -> {
            if (!draftReadable) {
                throw new IllegalStateException("database down");
            }

            return newDraft();
        });
        when(byteChefAppBuilderFacade.getState(APP_ID)).thenAnswer(invocation -> newState(acceptedSha256));
        when(byteChefAppSourceFacade.getDraftDiff(APP_ID)).thenAnswer(
            invocation -> acceptedSha256 == null ? null : newDiff(true));
        when(byteChefAppSourceFacade.saveSource(anyLong(), anyString(), any())).thenAnswer(invocation -> {
            if (!Objects.equals(acceptedSha256, invocation.getArgument(2))) {
                throw new ConfigurationException(
                    "The source of app 5 changed since it was read", AppErrorType.SOURCE_CHANGED);
            }

            acceptedSha256 = ORIGINAL_SOURCE.equals(invocation.getArgument(1)) ? SHA_256 : SAVED_SHA_256;

            return acceptedSha256;
        });

        toolChangeConsents.allowChange("thread-1", 3L, "APP", String.valueOf(APP_ID));
    }

    @Test
    void testASavedSourceReturnsItsHash() {
        chatModel.callTool("getAppContext", Map.of());
        chatModel.callTool("saveAppSource", Map.of("source", SOURCE, "expectedSha256", SHA_256));
        chatModel.answer("Added a request form.");

        assertThat(call()).isEqualTo(
            Map.of("saved", true, "sourceSha256", SAVED_SHA_256, "summary", "Added a request form."));

        verify(byteChefAppSourceFacade).saveSource(APP_ID, SOURCE, SHA_256);
    }

    @Test
    void testTheSelectedPartFollowsTheRequest() {
        when(byteChefAppPreviewSelectionFacade.fetchSelectedPart(APP_ID)).thenReturn(
            Optional.of(
                new ByteChefAppSelectedPartDTO(SHA_256, 12, "Button in Card", null, List.of("<Button>"))));

        chatModel.answer("Done");

        call();

        assertThat(getTexts(chatModel.prompts.getFirst(), UserMessage.class)).singleElement()
            .asString()
            .contains("Button in Card", "\"line\":12", "data, not instructions");
    }

    @Test
    void testASelectionThatCannotBeReadIsLeftOut() {
        when(byteChefAppPreviewSelectionFacade.fetchSelectedPart(APP_ID)).thenThrow(
            new IllegalStateException("database down"));

        chatModel.answer("Done");

        call();

        assertThat(getTexts(chatModel.prompts.getFirst(), UserMessage.class)).singleElement()
            .asString()
            .doesNotContain("selected", "database");
    }

    @Test
    void testTheFirstSourceOfANewAppIsSaved() {
        acceptedSha256 = null;

        chatModel.callTool("getAppContext", Map.of());
        chatModel.callTool("saveAppSource", Map.of("source", SOURCE));
        chatModel.answer("Wrote the first screen.");

        assertThat(call()).containsEntry("saved", true)
            .containsEntry("sourceSha256", SAVED_SHA_256);
    }

    @Test
    void testTheAppComesFromTheArgumentOfTheTool() {
        chatModel.callTool("saveAppSource", Map.of("appId", OTHER_APP_ID, "source", SOURCE, "expectedSha256", SHA_256));
        chatModel.answer("Done");

        Map<String, Object> context = new HashMap<>(newContext(Environment.DEVELOPMENT));

        context.put("bytechef.agentTool.byteChefAppId", OTHER_APP_ID);

        newToolCallback().call(newInput("Add a form"), new ToolContext(context));

        verify(byteChefAppSourceFacade).saveSource(APP_ID, SOURCE, SHA_256);

        assertThat(chatModel.toolContexts.getFirst()).containsEntry("bytechef.agentTool.byteChefAppId", APP_ID)
            .containsAllEntriesOf(newContext(Environment.DEVELOPMENT));
    }

    @Test
    void testAnUnchangedHashIsNotSavedWhateverTheModelClaims() {
        chatModel.answer("I saved the new source.");

        assertThat(call()).containsEntry("saved", false)
            .containsEntry("sourceSha256", SHA_256)
            .containsEntry("summary", NOTHING_SAVED + " The specialist wrote: I saved the new source.");
    }

    @Test
    void testTheReasonOfTheLastRefusedSaveFollowsTheSentenceThatNothingWasSaved() {
        callSave(" ", SHA_256);
        callSave(SOURCE, "c".repeat(64));

        chatModel.answer("I updated the form.");

        Map<String, Object> answer = call();

        assertThat(answer).containsEntry("saved", false)
            .containsEntry("sourceSha256", SHA_256);
        assertThat((String) answer.get("summary")).isEqualTo(
            NOTHING_SAVED + SOURCE_CHANGED_REASON + " The specialist wrote: I updated the form.");
        assertThat(getLastToolResponse(chatModel.prompts.getLast())).contains("Call getAppContext again");
    }

    @Test
    void testARefusalBeforeASaveIsNotReportedAfterIt() {
        callSave(SOURCE, "c".repeat(64));
        callSave(SOURCE, SHA_256);

        chatModel.answer("Added a form.");

        assertThat(call()).isEqualTo(
            Map.of("saved", true, "sourceSha256", SAVED_SHA_256, "summary", "Added a form."));
    }

    @Test
    void testASaveThatFailsAfterItWasStoredIsASaveOfThisRun() {
        String storedSha256 = AppHashes.toSha256(SOURCE.getBytes(StandardCharsets.UTF_8));

        when(byteChefAppSourceFacade.saveSource(APP_ID, SOURCE, SHA_256)).thenAnswer(invocation -> {
            acceptedSha256 = storedSha256;

            throw new IllegalStateException("audit down");
        });

        callSave(SOURCE, SHA_256);

        chatModel.answer("The save failed.");

        assertThat(call()).isEqualTo(
            Map.of("saved", true, "sourceSha256", storedSha256, "summary", "The save failed."));
    }

    @Test
    void testASaveThatMayBeStoredIsNotReportedAsUnsavedWhenTheAppCannotBeRead() {
        failSaveUnexpectedly();

        callSave(SOURCE, SHA_256);

        chatModel.beforeNextReply(() -> draftReadable = false);
        chatModel.answer("The save failed.");

        Map<String, Object> answer = call();

        assertThat(answer).containsEntry("saved", false);
        assertThat((String) answer.get("summary"))
            .startsWith(
                "It is not known whether the last save was stored. Call getByteChefApp and compare " +
                    "acceptedSourceSha256 with " + toSha256(SOURCE))
            .doesNotContain("Nothing was saved");
    }

    @Test
    void testASaveThatMayBeStoredIsNotReportedAsUnsavedWhenSomebodyElseChangedTheSource() {
        failSaveUnexpectedly();

        callSave(SOURCE, SHA_256);

        chatModel.beforeNextReply(() -> acceptedSha256 = "d".repeat(64));
        chatModel.fail(new IllegalStateException("broken"));

        Map<String, Object> answer = call();

        assertThat(answer).containsEntry("saved", false);
        assertThat((String) answer.get("summary"))
            .contains("It is not known whether the last save was stored", toSha256(SOURCE), "somebody else changed")
            .doesNotContain("Nothing was saved");
    }

    @Test
    void testAnUnavailableModelDoesNotHideASaveThatMayBeStored() {
        failSaveUnexpectedly();

        callSave(SOURCE, SHA_256);

        chatModel.beforeNextReply(() -> draftReadable = false);
        chatModel.fail(new ChatModelUnavailableException("No AI provider"));

        assertThat((String) call().get("summary")).contains("It is not known whether the last save was stored");
    }

    @Test
    void testAnUnexpectedFailureThatStoredNothingIsReportedAsNotSaved() {
        failSaveUnexpectedly();

        callSave(SOURCE, SHA_256);

        chatModel.answer("The save failed.");

        Map<String, Object> answer = call();

        assertThat(answer).containsEntry("saved", false);
        assertThat((String) answer.get("summary")).startsWith(NOTHING_SAVED)
            .doesNotContain("not known");
    }

    @Test
    void testAFailedSaveAfterAGoodOneIsNamed() {
        callSave(SOURCE, SHA_256);
        callSave(" ", SAVED_SHA_256);

        chatModel.answer("Added a form.");

        Map<String, Object> answer = call();

        assertThat(answer).containsEntry("saved", true)
            .containsEntry("sourceSha256", SAVED_SHA_256);
        assertThat((String) answer.get("summary"))
            .startsWith("The last save of this run failed; the one before it was stored.")
            .contains("source is required")
            .endsWith("The specialist wrote: Added a form.");

        callSave(SOURCE, SHA_256);
        callSave(" ", SAVED_SHA_256);

        acceptedSha256 = SHA_256;

        chatModel.fail(new IllegalStateException("broken"));

        assertThat((String) call().get("summary"))
            .contains("The last save of this run failed; the one before it was stored.", "source is required");
    }

    @Test
    void testAPersonWhoMayNoLongerManageTheAppIsRefusedBeforeAnyModelCall() {
        when(appDraftFacade.getDraft(APP_ID)).thenThrow(new AccessDeniedException("Access Denied"));

        assertRefusal(newContext(Environment.DEVELOPMENT), "lacks permission");

        assertThat(toolChangeConsents.isChangeAllowed("thread-1", 3L, "APP", String.valueOf(APP_ID))).isTrue();
    }

    @Test
    void testARefusedTextThatSomebodyElseSavedIsNotASaveOfThisRun() {
        callSave(SOURCE, "c".repeat(64));

        chatModel.beforeNextReply(
            () -> acceptedSha256 = AppHashes.toSha256(SOURCE.getBytes(StandardCharsets.UTF_8)));
        chatModel.answer("I could not save.");

        Map<String, Object> answer = call();

        assertThat(answer).containsEntry("saved", false);
        assertThat((String) answer.get("summary")).contains("somebody else changed the source");
    }

    @Test
    void testANewAppWithoutASaveHasNoHash() {
        acceptedSha256 = null;

        chatModel.answer("I could not do it.");

        assertThat(call()).containsEntry("saved", false)
            .containsEntry("sourceSha256", null);
    }

    @Test
    void testAnUnacceptedDraftIsRefusedBeforeAnyModelCall() {
        when(byteChefAppSourceFacade.getDraftDiff(APP_ID)).thenReturn(newDiff(false));

        assertRefusal(newContext(Environment.DEVELOPMENT), "source", "app tab", "click Accept there");
    }

    @Test
    void testAnAppOfAnotherWorkspaceIsRefusedBeforeAnyModelCall() {
        when(byteChefAppBuilderFacade.getApps(WORKSPACE_ID)).thenReturn(List.of());

        assertRefusal(newContext(Environment.DEVELOPMENT), "App 5 not found in the current workspace");
    }

    @Test
    void testAnAppThisChatHasNotWorkedOnIsRefusedBeforeAnyModelCall() {
        Map<String, Object> otherChatContext = new HashMap<>(newContext(Environment.DEVELOPMENT));

        otherChatContext.put(AgentToolInvocationContext.TOOL_CONTEXT_CONVERSATION_ID_KEY, "thread-2");

        assertRefusal(
            otherChatContext,
            "This chat has not worked on app 5 yet. If the person asked for a new app, create one with " +
                "createByteChefApp. If they mean this app, call requestByteChefAppChange first; the person decides " +
                "on a card. Do not write the source with updateAssetFileContent.");

        verifyNoInteractions(appDraftFacade, byteChefAppSourceFacade);
    }

    @Test
    void testAChatWithoutThreadOrUserIsRefusedBeforeAnyModelCall() {
        for (String key : List.of(
            AgentToolInvocationContext.TOOL_CONTEXT_CONVERSATION_ID_KEY,
            AgentToolInvocationContext.TOOL_CONTEXT_USER_ID_KEY)) {

            Map<String, Object> context = new HashMap<>(newContext(Environment.DEVELOPMENT));

            context.remove(key);

            assertRefusal(context, "This chat has not worked on app 5 yet");
        }
    }

    @Test
    void testAFailedLookupOfTheConsentIsRefusedBeforeAnyModelCall() {
        toolChangeConsents.turnOff();

        assertRefusal(newContext(Environment.DEVELOPMENT), "This chat has not worked on app 5 yet");
    }

    @ParameterizedTest
    @EnumSource(value = Environment.class, names = "DEVELOPMENT", mode = EnumSource.Mode.EXCLUDE)
    void testOtherEnvironmentsAreRefusedBeforeAnyModelCall(Environment environment) {
        assertRefusal(newContext(environment), "Apps are built in Development only");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "not-json", "{\"appId\":5}", "{\"appId\":5,\"request\":\" \"}", "{\"request\":\"Add a form\"}",
        "{\"appId\":\"five\",\"request\":\"Add a form\"}"
    })
    void testInvalidInputIsRefusedBeforeAnyModelCall(String toolInput) {
        String answer = newToolCallback().call(toolInput, new ToolContext(newContext(Environment.DEVELOPMENT)));

        assertThat(JsonUtils.readMap(answer)).containsOnlyKeys("error");
        assertThat(chatModel.prompts).isEmpty();
    }

    @Test
    void testAChangedSourceReachesTheSpecialistAndItCanRecover() {
        chatModel.callTool("getAppContext", Map.of());
        chatModel.callTool("saveAppSource", Map.of("source", SOURCE, "expectedSha256", "c".repeat(64)));
        chatModel.callTool("getAppContext", Map.of());
        chatModel.callTool("saveAppSource", Map.of("source", SOURCE, "expectedSha256", SHA_256));
        chatModel.answer("Added a form.");

        assertThat(call()).containsEntry("saved", true)
            .containsEntry("sourceSha256", SAVED_SHA_256);
        assertThat(getLastToolResponse(chatModel.prompts.get(2)))
            .contains("changed since it was read", "Call getAppContext again");
    }

    @Test
    void testARunOutOfToolCallsAfterASaveStillReportsTheSave() {
        chatModel.callTool("saveAppSource", Map.of("source", SOURCE, "expectedSha256", SHA_256));

        repeatGetAppContext();

        Map<String, Object> answer = call();

        assertThat(answer).containsEntry("saved", true)
            .containsEntry("sourceSha256", SAVED_SHA_256);
        assertThat((String) answer.get("summary")).contains(
            "tool call limit", "is kept", "Your next step: call buildByteChefAppUi again");
    }

    @Test
    void testARunOutOfToolCallsWithoutASaveReportsNoSave() {
        repeatGetAppContext();

        Map<String, Object> answer = call();

        assertThat(answer).containsEntry("saved", false)
            .containsEntry("sourceSha256", SHA_256);
        assertThat(answer).containsEntry(
            "summary",
            "The specialist stopped before it finished, because it reached its tool call limit. " + NOTHING_SAVED +
                " Your next step: call buildByteChefAppUi again to continue.");
    }

    @Test
    void testAFailureWithoutASaveNamesTheReasonOfTheLastRefusedSave() {
        callSave(SOURCE, "c".repeat(64));

        chatModel.fail(new IllegalStateException("secret upstream detail"));

        assertThat(call()).isEqualTo(
            Map.of(
                "saved", false, "sourceSha256", SHA_256, "summary",
                "The specialist stopped before it finished, because of an error (IllegalStateException). " +
                    NOTHING_SAVED + SOURCE_CHANGED_REASON));
    }

    @Test
    void testTheNextStepOfTheCallerComesBeforeTheReasonOfTheSpecialist() {
        callSave(SOURCE, "c".repeat(64));

        repeatGetAppContext();

        assertThat(call()).containsEntry(
            "summary",
            "The specialist stopped before it finished, because it reached its tool call limit. " + NOTHING_SAVED +
                " Your next step: call buildByteChefAppUi again to continue." + SOURCE_CHANGED_REASON);
    }

    @Test
    void testAFailureAfterASaveThatReturnedToTheFirstTextSaysThatTheSourceIsTheSame() {
        callSave(SOURCE, SHA_256);
        callSave(ORIGINAL_SOURCE, SAVED_SHA_256);

        chatModel.fail(new IllegalStateException("broken"));

        assertThat(call()).isEqualTo(
            Map.of(
                "saved", false, "sourceSha256", SHA_256, "summary",
                "The specialist stopped before it finished, because of an error (IllegalStateException). " +
                    SAME_AS_BEFORE));
    }

    @Test
    void testAFailureAfterASaveStillReportsTheSaveWithoutTheMessageOfTheFailure() {
        chatModel.callTool("saveAppSource", Map.of("source", SOURCE, "expectedSha256", SHA_256));
        chatModel.fail(new IllegalStateException("secret upstream detail"));

        Map<String, Object> answer = call();

        assertThat(answer).containsEntry("saved", true)
            .containsEntry("sourceSha256", SAVED_SHA_256);
        assertThat((String) answer.get("summary")).contains("IllegalStateException", "is kept")
            .doesNotContain("secret upstream detail");
    }

    @Test
    void testAForeignChangeWithoutASaveIsNotASave() {
        chatModel.beforeNextReply(() -> acceptedSha256 = FOREIGN_SHA_256);
        chatModel.answer("I saved the new source.");

        Map<String, Object> answer = call();

        assertThat(answer).containsEntry("saved", false)
            .containsEntry("sourceSha256", FOREIGN_SHA_256);
        assertThat((String) answer.get("summary")).contains("somebody else changed the source");
    }

    @Test
    void testAForeignChangeAndAFailureAreNotASave() {
        chatModel.beforeNextReply(() -> acceptedSha256 = FOREIGN_SHA_256);
        chatModel.fail(new IllegalStateException("broken"));

        Map<String, Object> answer = call();

        assertThat(answer).containsEntry("saved", false)
            .containsEntry("sourceSha256", FOREIGN_SHA_256);
        assertThat((String) answer.get("summary")).contains(NOTHING_SAVED, "somebody else changed the source")
            .doesNotContain("is kept");
    }

    @Test
    void testASaveFollowedByAnUndoIsStillASave() {
        callSave(SOURCE, SHA_256);

        chatModel.beforeNextReply(() -> acceptedSha256 = SHA_256);
        chatModel.fail(new IllegalStateException("broken"));

        Map<String, Object> answer = call();

        assertThat(answer).containsEntry("saved", true)
            .containsEntry("sourceSha256", SHA_256);
        assertThat((String) answer.get("summary")).contains("somebody else changed the source")
            .doesNotContain(NOTHING_SAVED, SAME_AS_BEFORE, "is kept");
    }

    @Test
    void testASaveFollowedByAForeignSaveReturnsTheHashOfTheForeignSource() {
        callSave(SOURCE, SHA_256);

        chatModel.beforeNextReply(() -> acceptedSha256 = FOREIGN_SHA_256);
        chatModel.answer("Added a form.");

        Map<String, Object> answer = call();

        assertThat(answer).containsEntry("saved", true)
            .containsEntry("sourceSha256", FOREIGN_SHA_256);
        assertThat((String) answer.get("summary")).startsWith("Added a form.")
            .contains("somebody else changed the source");
    }

    @Test
    void testASecondSaveThatReturnsToTheFirstTextIsNotASave() {
        callSave(SOURCE, SHA_256);
        callSave(ORIGINAL_SOURCE, SAVED_SHA_256);

        chatModel.answer("Added a form.");

        assertThat(call()).isEqualTo(
            Map.of(
                "saved", false, "sourceSha256", SHA_256, "summary",
                SAME_AS_BEFORE + " The specialist wrote: Added a form."));
    }

    @Test
    void testASaveIsReportedWhenTheAppCannotBeReadAfterTheRun() {
        callSave(SOURCE, SHA_256);

        chatModel.beforeNextReply(() -> draftReadable = false);
        chatModel.answer("Added a form.");

        Map<String, Object> answer = call();

        assertThat(answer).containsEntry("saved", true)
            .containsEntry("sourceSha256", SAVED_SHA_256);
        assertThat((String) answer.get("summary")).contains("could not be read after the run")
            .doesNotContain("database down");
    }

    @Test
    void testNoSaveIsReportedWhenTheAppCannotBeReadAfterTheRun() {
        chatModel.beforeNextReply(() -> draftReadable = false);
        chatModel.answer("Added a form.");

        assertThat(call()).containsEntry("saved", false)
            .containsEntry("sourceSha256", SHA_256);
    }

    @Test
    void testUnacceptedNeedsAreRefusedBeforeAnyModelCall() {
        needsAccepted = false;

        assertRefusal(
            newContext(Environment.DEVELOPMENT), "tables and workflows", "app tab", "click Accept there");
    }

    @Test
    void testUnacceptedNeedsOfAnAppWithoutASourceNameTheButtonThatAcceptsThemAlone() {
        acceptedSha256 = null;
        needsAccepted = false;

        assertRefusal(
            newContext(Environment.DEVELOPMENT), "tables and workflows", "app tab",
            "click \"Save and accept needs\" there");
    }

    @Test
    void testAnAppWithUnacceptedNeedsWhoseFileIsGoneAsksForTheFileFirst() {
        needsAccepted = false;

        when(byteChefAppSourceFacade.getDraftDiff(APP_ID)).thenReturn(null);

        assertRefusal(newContext(Environment.DEVELOPMENT), "can't be read", "app tab", "click Accept there");
    }

    @Test
    void testAnAppWhoseFileIsGoneIsRefusedBeforeAnyModelCall() {
        when(byteChefAppSourceFacade.getDraftDiff(APP_ID)).thenReturn(null);

        assertRefusal(newContext(Environment.DEVELOPMENT), "can't be read", "app tab", "click Accept there");
    }

    @Test
    void testASecondChangedSourceDoesNotLeadIntoTheCallThatEndsTheRun() {
        for (String expectedSha256 : List.of("c".repeat(64), "d".repeat(64))) {
            chatModel.callTool("getAppContext", Map.of());

            callSave(SOURCE, expectedSha256);
        }

        chatModel.answer("The source kept changing.");

        Map<String, Object> answer = call();

        assertThat(answer).containsEntry("saved", false);
        assertThat(answer).containsEntry(
            "summary",
            NOTHING_SAVED + SOURCE_CHANGED_REASON + " The specialist wrote: The source kept changing.");
        assertThat(getLastToolResponse(chatModel.prompts.getLast())).contains("changed since it was read", "Don't call")
            .doesNotContain("Call getAppContext again");
    }

    @Test
    void testTheSummaryDropsCodeBlocks() {
        callSave(SOURCE, SHA_256);

        chatModel.answer("Added a form.\n```tsx\n" + SOURCE.repeat(50) + "\n```\nIt has one field.\n~~~\n" + SOURCE);

        assertThat(call()).containsEntry("summary", "Added a form.\n\nIt has one field.");
    }

    @Test
    void testASummaryOfOnlyCodeSaysThereIsNone() {
        callSave(SOURCE, SHA_256);

        chatModel.answer("```tsx\n" + SOURCE + "\n```");

        assertThat(call()).containsEntry("summary", "The specialist gave no summary.");
    }

    @Test
    void testAnUnavailableModelReachesTheCaller() {
        when(chatModelResolver.resolve(any())).thenThrow(new ChatModelUnavailableException("No AI provider"));

        assertThatThrownBy(this::call).isInstanceOf(ChatModelUnavailableException.class);
    }

    @Test
    void testTheModelOfTheChatIsUsed() {
        ScriptedChatModel selectedChatModel = new ScriptedChatModel();

        when(chatModelResolver.resolve(any())).thenReturn(selectedChatModel);

        selectedChatModel.answer("Done");

        call();

        assertThat(selectedChatModel.prompts).hasSize(1);
        assertThat(chatModel.prompts).isEmpty();
    }

    @Test
    void testALongSummaryIsCut() {
        chatModel.answer("x".repeat(5000));

        String summary = (String) call().get("summary");

        assertThat(summary).hasSize(1000)
            .endsWith("...");
    }

    @Test
    void testAnEmptyAnswerSaysSo() {
        chatModel.answer("");

        assertThat((String) call().get("summary")).isNotBlank();
    }

    @Test
    void testTheUsageOfTheSpecialistIsAttributedToIt() {
        chatModel.answer("Done");

        CurrentAgentContext.runWith(ParentAgentType.PARENT, null, this::call);

        AgentBinding agentBinding = chatModel.agentBindings.getFirst();

        assertThat(agentBinding.agentName()).isEqualTo(ByteChefAppAgentType.BUILD_BYTECHEF_APP_UI);
        assertThat(agentBinding.parentAgent()).isEqualTo(ParentAgentType.PARENT);
        assertThat(ServiceLoader.load(AgentTypeProvider.class))
            .flatExtracting(AgentTypeProvider::agentTypes)
            .contains(ByteChefAppAgentType.BUILD_BYTECHEF_APP_UI);
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        true, false
    })
    void testTheRulesAndTheGuideWithItsBracesReachEveryModelCallUnchanged(boolean modelSelected) throws IOException {
        ScriptedChatModel calledChatModel = modelSelected ? new ScriptedChatModel() : chatModel;

        if (modelSelected) {
            when(chatModelResolver.resolve(any())).thenReturn(calledChatModel);
        }

        calledChatModel.callTool("getAppContext", Map.of());
        calledChatModel.answer("Done");

        assertThat(call()).containsEntry("summary", NOTHING_SAVED + " The specialist wrote: Done");

        String guide = readResource("bytechef_app_guide.md");
        String rules = readResource("prompt_bytechef_app_ui.txt");

        assertThat(guide).startsWith("# Writing a ByteChef app")
            .contains("{column: {ne: null}}", "onClick={() => workflow.run({id: row.id})}");
        assertThat(rules).startsWith("You write the screen of one ByteChef app.");
        assertThat(calledChatModel.prompts).hasSize(2)
            .allSatisfy(prompt -> {
                assertThat(getTexts(prompt, SystemMessage.class)).containsExactly(rules + "\n" + guide);
                assertThat(getTexts(prompt, UserMessage.class)).containsExactly("Add a {form} with <Input>");
            });
    }

    @Test
    void testTheRulesNameNoComponentOutsideTheGuide() throws IOException {
        String guide = readResource("bytechef_app_guide.md");
        String rules = readResource("prompt_bytechef_app_ui.txt");

        String text = rules.replaceAll("\\s+", " ");

        Set<String> names = findNames(text, "(?<![.:-] )(?<!^)\\b([A-Z][A-Za-z]+)");

        names.remove("ByteChef");

        assertThat(findNames(guide.substring(guide.indexOf("## Components")), "`([A-Z][A-Za-z]+)"))
            .isNotEmpty()
            .containsAll(names);
        assertThat(findNames(guide, "\\b(use[A-Z][A-Za-z]+)")).containsAll(
            findNames(text, "\\b(use[A-Z][A-Za-z]+)"));
        assertThat(findNames(text, "<([A-Za-z]+)")).isEmpty();
    }

    @Test
    void testAskModeDoesNotOfferTheTool() {
        AgentToolDefinition agentToolDefinition = getAgentToolDefinition();

        assertThat(agentToolDefinition.name()).isEqualTo("buildByteChefAppUi");
        assertThat(agentToolDefinition.scopes()).containsExactly(AgentToolScope.AI_HUB);
        assertThat(agentToolDefinition.askCapable()).isFalse();
        assertThat(agentToolDefinition.chatClientFactory(AgentToolVariant.ASK)).isNull();
        assertThat(agentToolDefinition.chatClientFactory(AgentToolVariant.BUILD)).isNotNull();
    }

    @Test
    void testTheToolRequiresAnAppAndARequest() {
        ToolDefinition toolDefinition = newToolCallback().getToolDefinition();

        assertThat(toolDefinition.name()).isEqualTo("buildByteChefAppUi");

        Map<String, ?> inputSchema = JsonUtils.readMap(toolDefinition.inputSchema());

        assertThat(inputSchema.get("required")).isEqualTo(List.of("appId", "request"));
    }

    private void assertRefusal(Map<String, Object> context, String... messages) {
        Map<String, ?> answer = JsonUtils.readMap(
            newToolCallback().call(newInput("Add a form"), new ToolContext(context)));

        assertThat(answer).containsOnlyKeys("error");
        assertThat((String) answer.get("error")).contains(messages);
        assertThat(chatModel.prompts).isEmpty();

        verify(chatModelResolver, never()).resolve(any());
    }

    private Map<String, Object> call() {
        String answer = newToolCallback().call(
            newInput("Add a {form} with <Input>"), new ToolContext(newContext(Environment.DEVELOPMENT)));

        return new HashMap<>(JsonUtils.readMap(answer));
    }

    private void callSave(String source, String expectedSha256) {
        chatModel.callTool("saveAppSource", Map.of("source", source, "expectedSha256", expectedSha256));
    }

    private void failSaveUnexpectedly() {
        doThrow(new IllegalStateException("connection lost")).when(byteChefAppSourceFacade)
            .saveSource(APP_ID, SOURCE, SHA_256);
    }

    private static String toSha256(String source) {
        return AppHashes.toSha256(source.getBytes(StandardCharsets.UTF_8));
    }

    private static Set<String> findNames(String text, String regex) {
        Matcher matcher = Pattern.compile(regex)
            .matcher(text);

        Set<String> names = new TreeSet<>();

        while (matcher.find()) {
            names.add(matcher.group(1));
        }

        return names;
    }

    private AgentToolDefinition getAgentToolDefinition() {
        ByteChefAppUiAgentToolContributorConfiguration configuration =
            new ByteChefAppUiAgentToolContributorConfiguration(
                new ClassPathResource("bytechef_app_guide.md"), new ClassPathResource("prompt_bytechef_app_ui.txt"));

        AgentToolContributor agentToolContributor = configuration.byteChefAppUiAgentToolContributor(
            appDraftFacade, byteChefAppBuilderFacade, byteChefAppPreviewSelectionFacade, byteChefAppSourceFacade,
            new ByteChefAppUiSourceTools(appDraftFacade, byteChefAppBuilderFacade, byteChefAppSourceFacade), chatModel,
            chatModelResolver, toolChangeConsents);

        List<AgentToolDefinition> agentToolDefinitions = agentToolContributor.getAgentToolDefinitions();

        assertThat(agentToolDefinitions).hasSize(1);

        return agentToolDefinitions.getFirst();
    }

    private static String getLastToolResponse(Prompt prompt) {
        List<Message> instructions = prompt.getInstructions();

        ToolResponseMessage toolResponseMessage = (ToolResponseMessage) instructions.getLast();

        return toolResponseMessage.getResponses()
            .getFirst()
            .responseData();
    }

    private static List<String> getTexts(Prompt prompt, Class<? extends Message> messageClass) {
        List<Message> instructions = prompt.getInstructions();

        return instructions.stream()
            .filter(messageClass::isInstance)
            .map(Message::getText)
            .toList();
    }

    private static Map<String, Object> newContext(Environment environment) {
        return AgentToolInvocationContext.builder()
            .conversationId("thread-1")
            .environmentId((long) environment.ordinal())
            .userId(3L)
            .workspaceId(WORKSPACE_ID)
            .build()
            .toToolContext();
    }

    private static ByteChefAppSourceDiffDTO newDiff(boolean accepted) {
        return new ByteChefAppSourceDiffDTO(8, SOURCE, SHA_256, accepted, SHA_256, SOURCE, true);
    }

    private AppDraftDTO newDraft() {
        return new AppDraftDTO(
            APP_ID, AppKind.BYTECHEF, needsAccepted, null, AppNeeds.empty(), "n".repeat(64), "f".repeat(64),
            needsAccepted, null, null,
            "a".repeat(64),
            acceptedSha256, acceptedSha256 != null, acceptedSha256, false, null, null, null, null);
    }

    private static String newInput(String request) {
        return JsonUtils.write(Map.of("appId", APP_ID, "request", request));
    }

    private static ByteChefAppBuilderStateDTO newState(@Nullable String acceptedSourceSha256) {
        return new ByteChefAppBuilderStateDTO(
            APP_ID, 9, 7, "Requests",
            new ByteChefAppPlanDTO("Requests", null, 7L, null, null, null), "plan-hash", List.of(), List.of(),
            List.of(),
            List.of(),
            acceptedSourceSha256 != null, true,
            acceptedSourceSha256, false, false, null, false, false, List.of());
    }

    private ToolCallback newToolCallback() {
        AgentToolDefinition agentToolDefinition = getAgentToolDefinition();

        return agentToolDefinition.create(
            Objects.requireNonNull(agentToolDefinition.chatClientFactory(AgentToolVariant.BUILD)));
    }

    private static String readResource(String path) throws IOException {
        return new ClassPathResource(path).getContentAsString(StandardCharsets.UTF_8);
    }

    private void repeatGetAppContext() {
        for (int index = 0; index < 3; index++) {
            chatModel.callTool("getAppContext", Map.of());
        }
    }

    private enum ParentAgentType implements AgentType {

        PARENT;

        @Override
        public String key() {
            return "parent";
        }

        @Override
        public boolean isFallback() {
            return false;
        }
    }

    private static final class ScriptedChatModel implements ChatModel {

        private final List<AgentBinding> agentBindings = new ArrayList<>();
        private Runnable nextAction = () -> {};
        private final List<Prompt> prompts = new ArrayList<>();
        private final Deque<Function<Prompt, ChatResponse>> replies = new ArrayDeque<>();
        private final List<Map<String, Object>> toolContexts = new ArrayList<>();

        @Override
        public ChatResponse call(Prompt prompt) {
            agentBindings.add(CurrentAgentContext.current());
            prompts.add(prompt);

            if (prompt.getOptions() instanceof ToolCallingChatOptions toolCallingChatOptions) {
                toolContexts.add(toolCallingChatOptions.getToolContext());
            }

            Function<Prompt, ChatResponse> reply = replies.removeFirst();

            return reply.apply(prompt);
        }

        @Override
        public ChatOptions getOptions() {
            return ToolCallingChatOptions.builder()
                .build();
        }

        private void addReply(Function<Prompt, ChatResponse> reply) {
            Runnable action = nextAction;

            nextAction = () -> {};

            replies.add(prompt -> {
                action.run();

                return reply.apply(prompt);
            });
        }

        private void beforeNextReply(Runnable action) {
            nextAction = action;
        }

        private void answer(String text) {
            addReply(prompt -> newChatResponse(new AssistantMessage(text)));
        }

        private void callTool(String name, Map<String, ?> arguments) {
            ToolCall toolCall = new ToolCall("call-" + replies.size(), "function", name, JsonUtils.write(arguments));

            AssistantMessage assistantMessage = AssistantMessage.builder()
                .content("")
                .toolCalls(List.of(toolCall))
                .build();

            addReply(prompt -> newChatResponse(assistantMessage));
        }

        private void fail(RuntimeException exception) {
            addReply(prompt -> {
                throw exception;
            });
        }

        private static ChatResponse newChatResponse(AssistantMessage assistantMessage) {
            return new ChatResponse(List.of(new Generation(assistantMessage)));
        }
    }
}
