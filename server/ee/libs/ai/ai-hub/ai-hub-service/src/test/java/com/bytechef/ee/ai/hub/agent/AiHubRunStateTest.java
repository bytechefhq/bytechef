/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import static org.assertj.core.api.Assertions.assertThat;

import com.agui.core.state.State;
import com.bytechef.ee.ai.hub.util.AiHubStateKeys;
import java.util.Arrays;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiHubRunStateTest {

    @Test
    void testInjectSetsEveryVerifiedKey() {
        State state = new State();

        AiHubRunState.inject(state, 3L, 7L, "thread-1", 2L, "tenant-1", "ana");

        Map<String, Object> stateMap = state.getState();

        assertThat(stateMap.get(AiHubStateKeys.AUTHENTICATED_USER_ID)).isEqualTo(3L);
        assertThat(stateMap.get(AiHubStateKeys.VERIFIED_WORKSPACE_ID)).isEqualTo(7L);
        assertThat(stateMap.get(AiHubStateKeys.VERIFIED_THREAD_ID)).isEqualTo("thread-1");
        assertThat(stateMap.get(AiHubStateKeys.VERIFIED_ENVIRONMENT_ID)).isEqualTo(2L);
        assertThat(stateMap.get(AiHubStateKeys.VERIFIED_TENANT_ID)).isEqualTo("tenant-1");
        assertThat(stateMap.get(AiHubStateKeys.AUTHENTICATED_LOGIN)).isEqualTo("ana");
    }

    @Test
    void testInjectReplacesALoginOfTheClient() {
        for (String login : Arrays.asList("ana", null)) {
            State state = new State();

            state.set(AiHubStateKeys.AUTHENTICATED_LOGIN, "forged");

            AiHubRunState.inject(state, 3L, 7L, "thread-1", 0L, "tenant-1", login);

            assertThat(state.get(AiHubStateKeys.AUTHENTICATED_LOGIN)).isEqualTo(login);
        }
    }

    @Test
    void testInjectOverwritesClientSuppliedValues() {
        State state = new State();

        state.set(AiHubStateKeys.AUTHENTICATED_USER_ID, 999L);
        state.set(AiHubStateKeys.VERIFIED_WORKSPACE_ID, 999L);
        state.set(AiHubStateKeys.VERIFIED_THREAD_ID, "forged-thread");

        AiHubRunState.inject(state, 3L, 7L, "thread-1", 0L, "tenant-1", "ana");

        Map<String, Object> stateMap = state.getState();

        assertThat(stateMap.get(AiHubStateKeys.AUTHENTICATED_USER_ID)).isEqualTo(3L);
        assertThat(stateMap.get(AiHubStateKeys.VERIFIED_WORKSPACE_ID)).isEqualTo(7L);
        assertThat(stateMap.get(AiHubStateKeys.VERIFIED_THREAD_ID)).isEqualTo("thread-1");
    }

    @Test
    void testResolveEnvironmentIdReturnsValueWithinRange() {
        assertThat(AiHubRunState.resolveEnvironmentId(1L)).isEqualTo(1L);
    }

    @Test
    void testResolveEnvironmentIdFallsBackToZeroWhenNull() {
        assertThat(AiHubRunState.resolveEnvironmentId(null)).isEqualTo(0L);
    }

    @Test
    void testResolveEnvironmentIdFallsBackToZeroWhenNegative() {
        assertThat(AiHubRunState.resolveEnvironmentId(-1L)).isEqualTo(0L);
    }

    @Test
    void testResolveEnvironmentIdFallsBackToZeroWhenOutOfRange() {
        assertThat(AiHubRunState.resolveEnvironmentId(999L)).isEqualTo(0L);
    }
}
