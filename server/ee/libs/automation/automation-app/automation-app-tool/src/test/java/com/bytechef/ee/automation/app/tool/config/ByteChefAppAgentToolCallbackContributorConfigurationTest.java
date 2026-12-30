/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.ai.tool.ToolArgumentCheck;
import com.bytechef.ai.tool.artifact.ToolArtifactRecorder;
import com.bytechef.ai.tool.consent.ToolChangeConsents;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.ee.automation.app.dto.AppPublishReviewDTO;
import com.bytechef.ee.automation.app.dto.AppPublishReviewDTO.State;
import com.bytechef.ee.automation.app.facade.AppAgentFacade;
import com.bytechef.ee.automation.app.facade.AppPublishReviewFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppBuilderFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppPreviewReportFacade;
import com.bytechef.ee.automation.app.tool.ByteChefAppReadTools;
import com.bytechef.ee.automation.app.tool.ByteChefAppTools;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ByteChefAppAgentToolCallbackContributorConfigurationTest {

    private static final String[] CARD_TOOL_NAMES = {
        "createByteChefApp", "publishProjectWithApps", "requestByteChefAppChange", "updateByteChefAppPlan"
    };

    private final AppPublishReviewFacade appPublishReviewFacade = mock(AppPublishReviewFacade.class);

    @Test
    void testBuildOffersEveryTool() {
        assertThat(getToolNames(AgentToolScope.AI_HUB, contributedToolCallback -> true)).containsExactlyInAnyOrder(
            "createByteChefApp", "deployByteChefAppWorkflows", "getByteChefApp", "getByteChefAppPreviewErrors",
            "getProjectPublishReview", "listByteChefAppAgents", "listByteChefApps", "publishProjectWithApps",
            "requestByteChefAppChange", "reviewByteChefAppPlan", "updateByteChefAppPlan");
    }

    @Test
    void testBuildPinsTheToolsThatStartAnApp() {
        assertThat(getToolNames(AgentToolScope.AI_HUB, ContributedToolCallback::pinned)).containsExactlyInAnyOrder(
            "createByteChefApp", "getByteChefApp", "listByteChefApps", "requestByteChefAppChange",
            "reviewByteChefAppPlan");
    }

    @Test
    void testCardsCannotBeExempted() {
        assertThat(getToolNames(AgentToolScope.AI_HUB, ContributedToolCallback::approvalRequired))
            .containsExactlyInAnyOrder(CARD_TOOL_NAMES);
        assertThat(
            getToolNames(
                AgentToolScope.AI_HUB, contributedToolCallback -> !contributedToolCallback.approvalExemptible()))
                    .containsExactlyInAnyOrder(CARD_TOOL_NAMES);
    }

    @Test
    void testOnlyCardsCheckTheirArguments() {
        assertThat(
            getToolNames(
                AgentToolScope.AI_HUB, contributedToolCallback -> contributedToolCallback.argumentCheck() != null))
                    .containsExactlyInAnyOrder(CARD_TOOL_NAMES);
    }

    @Test
    void testPublishChecksItsKeysAgainstTheReview() {
        when(appPublishReviewFacade.review(7)).thenReturn(
            List.of(
                new AppPublishReviewDTO(5, "Requests", State.SOURCE_UNREAD, null, "sha", "needs", false, "unread")));

        ToolArgumentCheck toolArgumentCheck = getToolCallbacks(AgentToolScope.AI_HUB)
            .stream()
            .filter(contributedToolCallback -> "publishProjectWithApps".equals(contributedToolCallback.name()))
            .map(ContributedToolCallback::argumentCheck)
            .findFirst()
            .orElseThrow();

        assertThat(toolArgumentCheck.findProblem(Map.of("projectId", 7))).contains("needs contentKeys and unreadKeys");
        assertThat(
            toolArgumentCheck.findProblem(Map.of("projectId", 7, "contentKeys", List.of(), "unreadKeys", List.of())))
                .contains("not those of the current review");
        assertThat(
            toolArgumentCheck.findProblem(
                Map.of("projectId", 7, "contentKeys", List.of(), "unreadKeys", List.of("unread")))).isNull();
    }

    @Test
    void testAskOffersOnlyTheReads() {
        assertThat(getToolNames(AgentToolScope.AI_HUB_ASK, contributedToolCallback -> true))
            .containsExactlyInAnyOrder("getByteChefApp", "listByteChefAppAgents", "listByteChefApps");
        assertThat(getToolNames(AgentToolScope.AI_HUB_ASK, ContributedToolCallback::approvalRequired)).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(value = AgentToolScope.class, names = {
        "AI_HUB", "AI_HUB_ASK"
    }, mode = EnumSource.Mode.EXCLUDE)
    void testOtherScopesOfferNothing(AgentToolScope agentToolScope) {
        assertThat(getToolNames(agentToolScope, contributedToolCallback -> true)).isEmpty();
    }

    private List<String> getToolNames(AgentToolScope agentToolScope, Predicate<ContributedToolCallback> predicate) {
        return getToolCallbacks(agentToolScope)
            .stream()
            .filter(predicate)
            .map(ContributedToolCallback::name)
            .toList();
    }

    private List<ContributedToolCallback> getToolCallbacks(AgentToolScope agentToolScope) {
        ByteChefAppBuilderFacade byteChefAppBuilderFacade = mock(ByteChefAppBuilderFacade.class);

        ByteChefAppTools byteChefAppTools = new ByteChefAppTools(
            appPublishReviewFacade, byteChefAppBuilderFacade, mock(ByteChefAppPreviewReportFacade.class),
            mock(ProjectDeploymentFacade.class), mock(ProjectFacade.class), mock(ToolArtifactRecorder.class),
            mock(ToolChangeConsents.class));

        AgentToolCallbackContributor agentToolCallbackContributor =
            new ByteChefAppAgentToolCallbackContributorConfiguration().byteChefAppAgentToolCallbackContributor(
                newProvider(new ByteChefAppReadTools(mock(AppAgentFacade.class), byteChefAppBuilderFacade)),
                newProvider(byteChefAppTools));

        return agentToolCallbackContributor.getToolCallbacks(agentToolScope);
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> newProvider(T tools) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);

        when(provider.getIfAvailable()).thenReturn(tools);

        return provider;
    }
}
