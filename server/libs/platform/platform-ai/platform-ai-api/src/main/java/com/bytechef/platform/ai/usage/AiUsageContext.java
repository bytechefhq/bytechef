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

package com.bytechef.platform.ai.usage;

import com.bytechef.platform.ai.guardrails.GuardrailsRun;
import com.bytechef.platform.configuration.context.EnvironmentContext;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.tenant.TenantContext;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public record AiUsageContext(
    AiUsageSource source, String tenantId, @Nullable Integer environmentId, @Nullable PlatformType platformType,
    @Nullable Long workspaceId, @Nullable Long userId, @Nullable String userLogin, @Nullable String agentId,
    @Nullable String conversationId, @Nullable Long connectedUserId, @Nullable Long jobPrincipalId,
    @Nullable Long jobId, @Nullable Long taskExecutionId, @Nullable String workflowId,
    @Nullable String componentName, @Nullable String provider, @JsonIgnore GuardrailsRun guardrailsRun) {

    public AiUsageContext {
        guardrailsRun = guardrailsRun == null ? new GuardrailsRun() : guardrailsRun;
    }

    public static Builder builder(AiUsageSource source) {
        return new Builder(source);
    }

    public AiUsageContext inWorkspace(long workspaceId) {
        Long currentWorkspaceId =
            guardrailsRun.getWorkspaceId() == null ? this.workspaceId : guardrailsRun.getWorkspaceId();

        if (!guardrailsRun.isInstallationScoped() && Objects.equals(currentWorkspaceId, workspaceId)) {
            return this;
        }

        Builder builder = toBuilder();

        return builder.guardrailsRun(guardrailsRun.forWorkspace(workspaceId))
            .build();
    }

    public AiUsageContext withComponentName(String componentName) {
        Builder builder = toBuilder();

        return builder.componentName(componentName)
            .provider(null)
            .build();
    }

    public AiUsageContext withProvider(String provider) {
        Builder builder = toBuilder();

        return builder.provider(provider)
            .build();
    }

    public @Nullable String resolveProvider() {
        return provider == null ? componentName : provider;
    }

    private Builder toBuilder() {
        Builder builder = new Builder(source);

        builder.tenantId = tenantId;
        builder.environmentId = environmentId;
        builder.platformType = platformType;
        builder.workspaceId = workspaceId;
        builder.userId = userId;
        builder.userLogin = userLogin;
        builder.agentId = agentId;
        builder.conversationId = conversationId;
        builder.connectedUserId = connectedUserId;
        builder.jobPrincipalId = jobPrincipalId;
        builder.jobId = jobId;
        builder.taskExecutionId = taskExecutionId;
        builder.workflowId = workflowId;
        builder.componentName = componentName;
        builder.provider = provider;
        builder.guardrailsRun = guardrailsRun;

        return builder;
    }

    public static final class Builder {

        private final AiUsageSource source;
        private String tenantId;
        private @Nullable Integer environmentId;
        private @Nullable PlatformType platformType;
        private @Nullable Long workspaceId;
        private @Nullable Long userId;
        private @Nullable String userLogin;
        private @Nullable String agentId;
        private @Nullable String conversationId;
        private @Nullable Long connectedUserId;
        private @Nullable Long jobPrincipalId;
        private @Nullable Long jobId;
        private @Nullable Long taskExecutionId;
        private @Nullable String workflowId;
        private @Nullable String componentName;
        private @Nullable String provider;
        private GuardrailsRun guardrailsRun = new GuardrailsRun();

        private Builder(AiUsageSource source) {
            this.source = source;
            this.tenantId = TenantContext.getCurrentTenantId();

            Environment environment = EnvironmentContext.fetchCurrentEnvironment();

            this.environmentId = environment == null ? null : environment.ordinal();
        }

        public Builder agentId(@Nullable String agentId) {
            this.agentId = agentId;

            return this;
        }

        public Builder componentName(@Nullable String componentName) {
            this.componentName = componentName;

            return this;
        }

        public Builder connectedUserId(@Nullable Long connectedUserId) {
            this.connectedUserId = connectedUserId;

            return this;
        }

        public Builder conversationId(@Nullable String conversationId) {
            this.conversationId = conversationId;

            return this;
        }

        public Builder environmentId(@Nullable Long environmentId) {
            if (environmentId != null) {
                this.environmentId = environmentId.intValue();
            }

            return this;
        }

        public Builder guardrailsRun(GuardrailsRun guardrailsRun) {
            this.guardrailsRun = guardrailsRun;

            return this;
        }

        public Builder jobId(@Nullable Long jobId) {
            this.jobId = jobId;

            return this;
        }

        public Builder jobPrincipalId(@Nullable Long jobPrincipalId) {
            this.jobPrincipalId = jobPrincipalId;

            return this;
        }

        public Builder platformType(@Nullable PlatformType platformType) {
            this.platformType = platformType;

            return this;
        }

        public Builder provider(@Nullable String provider) {
            this.provider = provider;

            return this;
        }

        public Builder taskExecutionId(@Nullable Long taskExecutionId) {
            this.taskExecutionId = taskExecutionId;

            return this;
        }

        public Builder userId(@Nullable Long userId) {
            this.userId = userId;

            return this;
        }

        public Builder userLogin(@Nullable String userLogin) {
            this.userLogin = userLogin;

            return this;
        }

        public Builder workflowId(@Nullable String workflowId) {
            this.workflowId = workflowId;

            return this;
        }

        public Builder workspaceId(@Nullable Long workspaceId) {
            this.workspaceId = workspaceId;

            return this;
        }

        public AiUsageContext build() {
            return new AiUsageContext(
                source, tenantId, environmentId, platformType, workspaceId, userId, userLogin, agentId, conversationId,
                connectedUserId, jobPrincipalId, jobId, taskExecutionId, workflowId, componentName, provider,
                guardrailsRun);
        }
    }
}
