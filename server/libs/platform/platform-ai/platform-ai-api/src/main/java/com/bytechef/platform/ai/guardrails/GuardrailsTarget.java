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

package com.bytechef.platform.ai.guardrails;

import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.ai.usage.GuardrailsRun;
import com.bytechef.platform.constant.PlatformType;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public record GuardrailsTarget(
    boolean installationScoped, @Nullable AiUsageSource source, @Nullable PlatformType platformType,
    @Nullable Long workspaceId,
    @Nullable String workflowId, @Nullable Long connectedUserId, @Nullable Long jobPrincipalId,
    @Nullable GuardrailsTarget parent) {

    private static final GuardrailsTarget INSTALLATION = new GuardrailsTarget(
        true, null, null, null, null, null, null, null);
    private static final GuardrailsTarget UNRESOLVED = new GuardrailsTarget(
        false, null, null, null, null, null, null, null);

    public static GuardrailsTarget of(@Nullable AiUsageContext aiUsageContext) {
        return aiUsageContext == null ? UNRESOLVED : of(aiUsageContext, aiUsageContext.guardrailsRun());
    }

    public static GuardrailsTarget ofInstallation() {
        return INSTALLATION;
    }

    public boolean isAssistant() {
        return source == AiUsageSource.AI_HUB || source == AiUsageSource.COPILOT;
    }

    public boolean isUnresolved() {
        return !installationScoped && platformType != PlatformType.EMBEDDED && workspaceId == null &&
            workflowId == null && connectedUserId == null && jobPrincipalId == null;
    }

    static GuardrailsTarget of(AiUsageContext aiUsageContext, GuardrailsRun guardrailsRun) {
        GuardrailsRun parentGuardrailsRun = guardrailsRun.getParent();

        if (parentGuardrailsRun != null) {
            return new GuardrailsTarget(
                false, aiUsageContext.source(), aiUsageContext.platformType(), guardrailsRun.getWorkspaceId(), null,
                aiUsageContext.connectedUserId(), null, of(aiUsageContext, parentGuardrailsRun));
        }

        return new GuardrailsTarget(
            guardrailsRun.isInstallationScoped(), aiUsageContext.source(), aiUsageContext.platformType(),
            aiUsageContext.workspaceId(),
            aiUsageContext.workflowId(), aiUsageContext.connectedUserId(), aiUsageContext.jobPrincipalId(), null);
    }
}
