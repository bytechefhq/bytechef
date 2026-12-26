/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.tool;

import com.bytechef.ai.agent.tool.ToolFailures;
import com.bytechef.ai.tool.consent.ToolChangeConsents;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.ai.tool.context.ToolEnvironmentContext;
import com.bytechef.ai.tool.exception.UnknownEnvironmentException;
import com.bytechef.ee.automation.app.dto.AppDraftDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDiffDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSummaryDTO;
import com.bytechef.ee.automation.app.facade.ByteChefAppBuilderFacade;
import com.bytechef.ee.automation.app.tool.exception.ByteChefAppToolErrorType;
import com.bytechef.exception.AbstractException;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.security.access.AccessDeniedException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class ByteChefAppToolChecks {

    static final String APP_RESOURCE_TYPE = "APP";

    private ByteChefAppToolChecks() {
    }

    static boolean allowChange(
        Logger log, ToolChangeConsents toolChangeConsents, @Nullable ToolContext toolContext, long appId) {

        AgentToolInvocationContext invocationContext = AgentToolInvocationContext.fromToolContext(toolContext);

        if (invocationContext == null) {
            return false;
        }

        boolean allowed = false;

        try {
            allowed = toolChangeConsents.allowChange(
                invocationContext.conversationId(), invocationContext.userId(), APP_RESOURCE_TYPE,
                String.valueOf(appId));
        } catch (RuntimeException exception) {
            log.error("Failed to store that this chat may change app {}", appId, exception);
        }

        if (!allowed) {
            log.warn(
                "Changes of app {} are not allowed in the chat with threadId={}", appId,
                invocationContext.conversationId());
        }

        return allowed;
    }

    static void checkApp(ByteChefAppBuilderFacade byteChefAppBuilderFacade, long workspaceId, long appId) {
        List<ByteChefAppSummaryDTO> apps = byteChefAppBuilderFacade.getApps(workspaceId);

        boolean inWorkspace = apps.stream()
            .anyMatch(app -> app.appId() == appId);

        if (!inWorkspace) {
            throw newRefusal("App %s not found in the current workspace".formatted(appId));
        }
    }

    static void checkChangeAllowed(
        Logger log, ToolChangeConsents toolChangeConsents, @Nullable ToolContext toolContext, long appId) {

        if (!isChangeAllowed(log, toolChangeConsents, toolContext, appId)) {
            throw newRefusal(
                ("This chat has not worked on app %s yet. If the person asked for a new app, create one with " +
                    "createByteChefApp. If they mean this app, call requestByteChefAppChange first; the person " +
                    "decides on a card. Do not write the source with updateAssetFileContent.").formatted(appId));
        }
    }

    static void checkSourceWritable(AppDraftDTO draft, @Nullable ByteChefAppSourceDiffDTO sourceDiff) {
        if (sourceDiff != null && !sourceDiff.accepted()) {
            throw newRefusal(
                "The source of this app has changes that nobody accepted yet, and writing it now would overwrite " +
                    "them. Ask the person to review them in the app tab and click Accept there first");
        }

        if (sourceDiff == null && draft.acceptedSourceSha256() != null) {
            throw newRefusal(
                "The earlier source of this app can't be read, because its file is gone, and writing a new one would " +
                    "lose the screen. Ask the person to choose a source file in the app tab and click Accept there " +
                    "first");
        }

        if (!draft.needsAccepted()) {
            throw newRefusal(
                ("The tables and workflows this app uses have changes that nobody accepted yet, so its source can't " +
                    "be saved. Ask the person to review them in the app tab and click %s there first").formatted(
                        sourceDiff == null ? "\"Save and accept needs\"" : "Accept"));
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
        if (exception instanceof AccessDeniedException || hasOwnMessage(exception)) {
            if (exception instanceof ConfigurationException configurationException) {
                log.debug("Refused to {}", operation, configurationException);

                return configurationException;
            }

            return ToolFailures.toExecutionException(
                log, operation, "Failed to " + operation, exception, ByteChefAppToolErrorType.TOOL_FAILED);
        }

        log.error("Failed to {}", operation, exception);

        Class<? extends RuntimeException> exceptionClass = exception.getClass();

        return new ExecutionException(
            "Failed to " + operation + ": " + exceptionClass.getSimpleName(), exception,
            ByteChefAppToolErrorType.TOOL_FAILED);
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

    private static boolean isChangeAllowed(
        Logger log, ToolChangeConsents toolChangeConsents, @Nullable ToolContext toolContext, long appId) {

        AgentToolInvocationContext invocationContext = AgentToolInvocationContext.fromToolContext(toolContext);

        if (invocationContext == null) {
            return false;
        }

        try {
            return toolChangeConsents.isChangeAllowed(
                invocationContext.conversationId(), invocationContext.userId(), APP_RESOURCE_TYPE,
                String.valueOf(appId));
        } catch (RuntimeException exception) {
            log.error("Failed to read whether this chat may change app {}", appId, exception);

            return false;
        }
    }

    private static List<Throwable> getCauses(Throwable exception) {
        List<Throwable> throwables = new ArrayList<>();
        Throwable throwable = exception;

        while (throwable != null && !throwables.contains(throwable)) {
            throwables.add(throwable);

            throwable = throwable.getCause();
        }

        return throwables.subList(1, throwables.size());
    }

    private static boolean hasOwnMessage(Throwable exception) {
        String message = exception.getMessage();

        if (message == null || message.isBlank()) {
            return false;
        }

        List<Throwable> causes = getCauses(exception);

        return causes.stream()
            .noneMatch(
                cause -> message.equals(cause.toString()) ||
                    (message.equals(cause.getMessage()) && !isWrittenForTheCaller(cause)));
    }

    private static boolean isWrittenForTheCaller(Throwable exception) {
        return exception instanceof AbstractException || exception instanceof IllegalArgumentException ||
            exception instanceof NoSuchElementException;
    }
}
