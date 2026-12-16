/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.customcomponent.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.ee.platform.customcomponent.configuration.facade.CustomComponentFacade;
import com.bytechef.ee.platform.customcomponent.tool.CustomComponentTools;
import com.bytechef.ee.platform.customcomponent.tool.ReadCustomComponentTools;
import java.util.EnumSet;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class CustomComponentAgentToolCallbackContributorConfigurationTest {

    private final CustomComponentTools customComponentTools =
        new CustomComponentTools(mock(CustomComponentFacade.class));

    @Test
    void testTheBuildHubGetsTheListAndTheDeleteThatNeedsApproval() {
        assertThat(contribute(AgentToolScope.AI_HUB, customComponentTools))
            .extracting(ContributedToolCallback::name, ContributedToolCallback::approvalRequired)
            .containsExactlyInAnyOrder(tuple("listCustomComponents", false), tuple("deleteCustomComponent", true));
    }

    @Test
    void testOtherScopesGetNothing() {
        for (AgentToolScope scope : EnumSet.complementOf(EnumSet.of(AgentToolScope.AI_HUB))) {
            assertThat(contribute(scope, customComponentTools)).isEmpty();
        }
    }

    @Test
    void testContributesNothingWithoutTheCustomComponentTools() {
        assertThat(contribute(AgentToolScope.AI_HUB, null)).isEmpty();
    }

    private static List<ContributedToolCallback> contribute(
        AgentToolScope scope, @Nullable CustomComponentTools customComponentTools) {

        ReadCustomComponentTools readCustomComponentTools =
            customComponentTools == null ? null : new ReadCustomComponentTools(mock(CustomComponentFacade.class));

        AgentToolCallbackContributor contributor = new CustomComponentAgentToolCallbackContributorConfiguration()
            .customComponentAgentToolCallbackContributor(
                provider(customComponentTools), provider(readCustomComponentTools));

        return contributor.getToolCallbacks(scope);
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> provider(@Nullable T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);

        when(provider.getIfAvailable()).thenReturn(value);

        return provider;
    }
}
