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

package com.bytechef.platform.ai.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ai.copilot.tool.context.LookupPropertyTracker;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.automation.configuration.security.AutomationAuthorizationContext;
import com.bytechef.platform.configuration.context.EnvironmentContext;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.execution.ToolExecutionException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

@ExtendWith(ObjectMapperSetupExtension.class)
class RehydrateContextToolCallbackTest {

    private static final class RecordingRehydrator extends SecurityContextRehydrator {

        private Long observedUserId;

        private RecordingRehydrator() {
            super(null, null);
        }

        @Override
        public <T> T withUserSecurityContext(@Nullable Long userId, Supplier<T> action) {
            observedUserId = userId;

            return action.get();
        }
    }

    private static final class ProbeToolCallback implements ToolCallback {

        private String tenantSeenInside;
        private Authentication authenticationSeenInside;
        private boolean skipChecksSeenInside;
        private Environment environmentSeenInside;

        @Override
        public ToolDefinition getToolDefinition() {
            return ToolDefinition.builder()
                .name("probe")
                .description("probe")
                .inputSchema("{\"type\":\"object\"}")
                .build();
        }

        @Override
        public String call(String toolInput) {
            return call(toolInput, null);
        }

        @Override
        public String call(String toolInput, @Nullable ToolContext toolContext) {
            tenantSeenInside = TenantContext.getCurrentTenantId();
            authenticationSeenInside = SecurityContextHolder.getContext()
                .getAuthentication();
            skipChecksSeenInside = AutomationAuthorizationContext.isSkipChecks();
            environmentSeenInside = EnvironmentContext.getCurrentEnvironment();

            return "ok";
        }
    }

    @Test
    void testRecordsLookupPropertiesFromTheToolResult() {
        ToolCallback lookupPropertyTool = new ToolCallback() {

            @Override
            public ToolDefinition getToolDefinition() {
                return ToolDefinition.builder()
                    .name("getTaskProperties")
                    .description("getTaskProperties")
                    .inputSchema("{\"type\":\"object\"}")
                    .build();
            }

            @Override
            public String call(String toolInput) {
                return "{\"channel\": { \"value\": \"string\", \"lookupRequired\": true, \"lookupDependsOn\": [] }}";
            }
        };

        Map<String, Object> context = new HashMap<>();

        LookupPropertyTracker.install(context);

        ToolContext toolContext = new ToolContext(context);

        RehydrateContextToolCallback.wrap(lookupPropertyTool, new RecordingRehydrator())
            .call("{}", toolContext);

        assertThat(LookupPropertyTracker.fetchUnresolvedPropertyMentionedIn(
            toolContext, List.of("Which Slack channel?"))).isEqualTo("channel");
    }

    @Test
    void testReportsAMissingRequiredNumberAsAToolError() {
        ToolCallback getRunTool = ToolCallbacks.from(new RunTools())[0];

        ToolCallback wrapped = RehydrateContextToolCallback.wrap(getRunTool, new RecordingRehydrator());

        assertThatThrownBy(() -> wrapped.call("{\"id\":\"17\"}", new ToolContext(Map.of())))
            .isInstanceOf(ToolExecutionException.class)
            .hasMessageContaining("getRun")
            .hasMessageContaining("runId");

        assertThat(wrapped.call("{\"runId\":\"17\"}", new ToolContext(Map.of()))).contains("run 17");
    }

    @AfterEach
    void tearDown() {
        EnvironmentContext.clear();
    }

    @Test
    void testSetsTenantAndUserInsideCallThenRestores() {
        TenantContext.setCurrentTenantId(TenantContext.DEFAULT_TENANT_ID);

        ProbeToolCallback probe = new ProbeToolCallback();
        RecordingRehydrator rehydrator = new RecordingRehydrator();

        ToolCallback wrapped = RehydrateContextToolCallback.wrap(probe, rehydrator);

        Map<String, Object> map = AgentToolInvocationContext.builder()
            .userId(42L)
            .tenantId("acme")
            .build()
            .toToolContext();

        String result = wrapped.call("{}", new ToolContext(map));

        assertThat(result).isEqualTo("ok");
        assertThat(probe.tenantSeenInside).isEqualTo("acme");
        assertThat(rehydrator.observedUserId).isEqualTo(42L);
        assertThat(TenantContext.getCurrentTenantId()).isEqualTo(TenantContext.DEFAULT_TENANT_ID);
    }

    @Test
    void testRestoresCapturedAuthenticationAndSkipsUserIdRehydration() {
        TenantContext.setCurrentTenantId(TenantContext.DEFAULT_TENANT_ID);
        SecurityContextHolder.clearContext();

        ProbeToolCallback probe = new ProbeToolCallback();
        RecordingRehydrator rehydrator = new RecordingRehydrator();

        ToolCallback wrapped = RehydrateContextToolCallback.wrap(probe, rehydrator);

        Authentication authentication = new UsernamePasswordAuthenticationToken("captured-user", "");

        Map<String, Object> map =
            AgentToolInvocationContext.builder()
                .userId(42L)
                .tenantId("acme")
                .authentication(authentication)
                .build()
                .toToolContext();

        String result = wrapped.call("{}", new ToolContext(map));

        assertThat(result).isEqualTo("ok");
        assertThat(probe.tenantSeenInside).isEqualTo("acme");
        assertThat(probe.authenticationSeenInside).isSameAs(authentication);
        // The captured Authentication wins: the userId-based rehydrator is never consulted.
        assertThat(rehydrator.observedUserId).isNull();
        assertThat(TenantContext.getCurrentTenantId()).isEqualTo(TenantContext.DEFAULT_TENANT_ID);
        assertThat(SecurityContextHolder.getContext()
            .getAuthentication()).isNull();
    }

    @Test
    void testNeverArmsSkipChecksForACarriedConnectedUserAuthentication() {
        TenantContext.setCurrentTenantId(TenantContext.DEFAULT_TENANT_ID);
        SecurityContextHolder.clearContext();

        ProbeToolCallback probe = new ProbeToolCallback();

        ToolCallback wrapped = RehydrateContextToolCallback.wrap(probe, new RecordingRehydrator());

        Authentication authentication = new UsernamePasswordAuthenticationToken("connected-user", "");

        Map<String, Object> map =
            AgentToolInvocationContext.builder()
                .tenantId("acme")
                .authentication(authentication)
                .build()
                .toToolContext();

        String result = wrapped.call("{}", new ToolContext(map));

        assertThat(result).isEqualTo("ok");
        assertThat(probe.authenticationSeenInside).isSameAs(authentication);
        assertThat(probe.tenantSeenInside).isEqualTo("acme");

        assertThat(probe.skipChecksSeenInside).isFalse();
        assertThat(AutomationAuthorizationContext.isSkipChecks()).isFalse();
    }

    @Test
    void testDoesNotInheritAnOuterSkipModeFromTheDispatchingThread() throws Throwable {
        TenantContext.setCurrentTenantId(TenantContext.DEFAULT_TENANT_ID);
        SecurityContextHolder.clearContext();

        ProbeToolCallback probe = new ProbeToolCallback();

        ToolCallback wrapped = RehydrateContextToolCallback.wrap(probe, new RecordingRehydrator());

        Authentication authentication = new UsernamePasswordAuthenticationToken("connected-user", "");

        Map<String, Object> map = AutomationAuthorizationContext.callSkippingChecks(
            () -> AgentToolInvocationContext.builder()
                .tenantId("acme")
                .authentication(authentication)
                .build()
                .toToolContext());

        AtomicReference<Throwable> workerFailure = new AtomicReference<>();

        Thread thread = new Thread(() -> wrapped.call("{}", new ToolContext(map)));

        thread.setUncaughtExceptionHandler((failedThread, throwable) -> workerFailure.set(throwable));

        thread.start();
        thread.join();

        assertThat(workerFailure.get()).isNull();
        assertThat(probe.authenticationSeenInside).isSameAs(authentication);
        assertThat(probe.skipChecksSeenInside).isFalse();
    }

    @Test
    void testDoesNotSkipChecksWhenFlagAbsent() {
        TenantContext.setCurrentTenantId(TenantContext.DEFAULT_TENANT_ID);

        ProbeToolCallback probe = new ProbeToolCallback();

        ToolCallback wrapped = RehydrateContextToolCallback.wrap(probe, new RecordingRehydrator());

        Map<String, Object> map = AgentToolInvocationContext.builder()
            .userId(42L)
            .tenantId("acme")
            .build()
            .toToolContext();

        wrapped.call("{}", new ToolContext(map));

        assertThat(probe.skipChecksSeenInside).isFalse();
    }

    @Test
    void testBindsEnvironmentInsideCallThenClears() {
        TenantContext.setCurrentTenantId(TenantContext.DEFAULT_TENANT_ID);

        ProbeToolCallback probe = new ProbeToolCallback();

        ToolCallback wrapped = RehydrateContextToolCallback.wrap(probe, new RecordingRehydrator());

        Map<String, Object> map = AgentToolInvocationContext.builder()
            .userId(42L)
            .environmentId((long) Environment.STAGING.ordinal())
            .tenantId("acme")
            .build()
            .toToolContext();

        String result = wrapped.call("{}", new ToolContext(map));

        assertThat(result).isEqualTo("ok");
        // The Reactor worker thread sees the invocation's environment, not the unbound default.
        assertThat(probe.environmentSeenInside).isEqualTo(Environment.STAGING);
        // ... and the ThreadLocal returns to its unbound default (PRODUCTION) afterward.
        assertThat(EnvironmentContext.getCurrentEnvironment()).isEqualTo(Environment.PRODUCTION);
    }

    @Test
    void testLeavesEnvironmentUnboundWhenIdAbsent() {
        TenantContext.setCurrentTenantId(TenantContext.DEFAULT_TENANT_ID);

        ProbeToolCallback probe = new ProbeToolCallback();

        ToolCallback wrapped = RehydrateContextToolCallback.wrap(probe, new RecordingRehydrator());

        Map<String, Object> map = AgentToolInvocationContext.builder()
            .userId(42L)
            .tenantId("acme")
            .build()
            .toToolContext();

        wrapped.call("{}", new ToolContext(map));

        // No environment in the context → left unbound, resolving to the PRODUCTION default downstream.
        assertThat(probe.environmentSeenInside).isEqualTo(Environment.PRODUCTION);
    }

    @Test
    void testIdempotentWrap() {
        RecordingRehydrator rehydrator = new RecordingRehydrator();
        ToolCallback wrapped = RehydrateContextToolCallback.wrap(new ProbeToolCallback(), rehydrator);

        assertThat(RehydrateContextToolCallback.wrap(wrapped, rehydrator)).isSameAs(wrapped);
    }

    @Test
    void testNoToolContextPassesThrough() {
        ToolCallback wrapped = RehydrateContextToolCallback.wrap(new ProbeToolCallback(), new RecordingRehydrator());

        assertThat(wrapped.call("{}")).isEqualTo("ok");
    }

    @Test
    void testTenantRestoredAndExceptionPropagatedOnDelegateThrow() {
        TenantContext.setCurrentTenantId(TenantContext.DEFAULT_TENANT_ID);

        ToolCallback throwingDelegate = new ToolCallback() {

            @Override
            public ToolDefinition getToolDefinition() {
                return ToolDefinition.builder()
                    .name("thrower")
                    .description("thrower")
                    .inputSchema("{\"type\":\"object\"}")
                    .build();
            }

            @Override
            public String call(String toolInput) {
                return call(toolInput, null);
            }

            @Override
            public String call(String toolInput, @Nullable ToolContext toolContext) {
                throw new RuntimeException("boom");
            }
        };

        ToolCallback wrapped = RehydrateContextToolCallback.wrap(throwingDelegate, new RecordingRehydrator());

        Map<String, Object> map = AgentToolInvocationContext.builder()
            .userId(1L)
            .tenantId("acme")
            .build()
            .toToolContext();

        assertThatThrownBy(() -> wrapped.call("{}", new ToolContext(map)))
            .isInstanceOf(RuntimeException.class)
            .hasMessage("boom");

        assertThat(TenantContext.getCurrentTenantId()).isEqualTo(TenantContext.DEFAULT_TENANT_ID);
    }

    static class RunTools {

        @Tool(description = "Get a run")
        String getRun(@ToolParam(description = "The run id") long runId) {
            return "run " + runId;
        }
    }
}
