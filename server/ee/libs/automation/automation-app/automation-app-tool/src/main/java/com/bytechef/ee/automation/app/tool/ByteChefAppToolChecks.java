/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.tool;

import com.bytechef.ai.agent.tool.ToolErrors;
import com.bytechef.ai.agent.tool.ToolFailures;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.ai.tool.context.ToolEnvironmentContext;
import com.bytechef.ai.tool.exception.UnknownEnvironmentException;
import com.bytechef.ee.automation.app.dto.ByteChefAppSummaryDTO;
import com.bytechef.ee.automation.app.facade.ByteChefAppBuilderFacade;
import com.bytechef.ee.automation.app.tool.exception.ByteChefAppToolErrorType;
import com.bytechef.exception.AbstractException;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class ByteChefAppToolChecks {

    private ByteChefAppToolChecks() {
    }

    static void checkApp(ByteChefAppBuilderFacade byteChefAppBuilderFacade, long workspaceId, long appId) {
        List<ByteChefAppSummaryDTO> apps = byteChefAppBuilderFacade.getApps(workspaceId);

        boolean inWorkspace = apps.stream()
            .anyMatch(app -> app.appId() == appId);

        if (!inWorkspace) {
            throw newRefusal("App %s not found in the current workspace".formatted(appId));
        }
    }

    static long getDevelopmentWorkspaceId(@Nullable ToolContext toolContext) {
        checkDevelopment(toolContext);

        AgentToolInvocationContext invocationContext = AgentToolInvocationContext.fromToolContext(toolContext);
        Long workspaceId = invocationContext == null ? null : invocationContext.workspaceId();

        if (workspaceId == null) {
            throw newRefusal("This chat has no workspace. Ask the person to open AI Hub in a workspace");
        }

        return workspaceId;
    }

    static ExecutionException newRefusal(String message) {
        return new ExecutionException(message, ByteChefAppToolErrorType.TOOL_REFUSED);
    }

    static AbstractException toFailure(Logger log, String operation, RuntimeException exception) {
        String detail = ToolErrors.toUserFacingDetail(exception);
        boolean ownMessage = detail.equals(exception.getMessage());

        if (ownMessage && exception instanceof ConfigurationException configurationException) {
            log.debug("Refused to {}", operation, configurationException);

            return configurationException;
        }

        if (!ownMessage && exception instanceof ExecutionException) {
            log.error("Failed to {}", operation, exception);

            return new ExecutionException(
                "Failed to " + operation + ": " + detail, exception, ByteChefAppToolErrorType.TOOL_FAILED);
        }

        return ToolFailures.toExecutionException(
            log, operation, "Failed to " + operation, exception, ByteChefAppToolErrorType.TOOL_FAILED);
    }

    private static void checkDevelopment(@Nullable ToolContext toolContext) {
        long environmentId;

        try {
            environmentId = ToolEnvironmentContext.resolveEnvironmentId(null, toolContext);
        } catch (UnknownEnvironmentException unknownEnvironmentException) {
            throw new ExecutionException(
                "Apps are built in Development only, and the environment of this chat is unknown",
                unknownEnvironmentException, ByteChefAppToolErrorType.TOOL_REFUSED);
        }

        Environment environment = Environment.values()[Math.toIntExact(environmentId)];

        if (environment != Environment.DEVELOPMENT) {
            throw newRefusal(
                "Apps are built in Development only, and this chat is in %s. Ask the person to switch to Development"
                    .formatted(environment));
        }
    }
}
