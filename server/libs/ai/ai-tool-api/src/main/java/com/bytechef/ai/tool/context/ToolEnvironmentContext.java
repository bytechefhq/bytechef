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

package com.bytechef.ai.tool.context;

import com.bytechef.ai.tool.exception.UnknownEnvironmentException;
import com.bytechef.platform.configuration.context.EnvironmentContext;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.web.authentication.ApiKeyBoundPrincipal;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @author Ivica Cardic
 */
public final class ToolEnvironmentContext {

    private static final Logger log = LoggerFactory.getLogger(ToolEnvironmentContext.class);

    private static final String TOOL_CONTEXT_ENVIRONMENT_ID_KEY =
        ScopedToolContextKeys.TOOL_CONTEXT_ENVIRONMENT_ID_KEY;

    private ToolEnvironmentContext() {
    }

    public static long resolveEnvironmentId(@Nullable String requestedEnvironment, @Nullable ToolContext toolContext) {
        ApiKeyBoundPrincipal apiKeyBoundPrincipal = ApiKeyBoundPrincipal.fetchCurrent()
            .orElse(null);

        if (requestedEnvironment != null && !requestedEnvironment.isBlank()) {
            Environment environment = toEnvironment(requestedEnvironment);

            if (apiKeyBoundPrincipal != null && environment != apiKeyBoundPrincipal.environment()) {
                throw new UnknownEnvironmentException(
                    "Environment " + environment + " is not the environment " + apiKeyBoundPrincipal.environment() +
                        " this API key belongs to.");
            }

            return environment.ordinal();
        }

        Object contextEnvironmentValue = getContextValue(toolContext, TOOL_CONTEXT_ENVIRONMENT_ID_KEY);

        if (contextEnvironmentValue == null) {
            contextEnvironmentValue = getContextValue(
                toolContext, AgentToolInvocationContext.TOOL_CONTEXT_ENVIRONMENT_ID_KEY);
        }

        if (contextEnvironmentValue == null) {
            if (apiKeyBoundPrincipal != null) {
                Environment apiKeyEnvironment = apiKeyBoundPrincipal.environment();

                return apiKeyEnvironment.ordinal();
            }

            Environment boundEnvironment = EnvironmentContext.fetchCurrentEnvironment();

            if (boundEnvironment == null) {
                throw new UnknownEnvironmentException(
                    "environment is required - ask the user which environment to work in (DEVELOPMENT, STAGING " +
                        "or PRODUCTION) and pass it as environment.");
            }

            return boundEnvironment.ordinal();
        }

        Long contextEnvironmentId = asLong(contextEnvironmentValue);

        if (contextEnvironmentId == null || contextEnvironmentId < 0 ||
            contextEnvironmentId >= Environment.values().length) {

            throw new UnknownEnvironmentException(
                "The environment of this conversation could not be determined (invalid environment id '" +
                    contextEnvironmentValue + "'). Supply environment (DEVELOPMENT, STAGING, or PRODUCTION) " +
                    "explicitly.");
        }

        return contextEnvironmentId;
    }

    public static <T> T callInEnvironment(long environmentId, Supplier<T> call) {
        Environment previousEnvironment = EnvironmentContext.fetchCurrentEnvironment();

        EnvironmentContext.set(Math.toIntExact(environmentId));

        try {
            return call.get();
        } finally {
            if (previousEnvironment == null) {
                EnvironmentContext.clear();
            } else {
                EnvironmentContext.set(previousEnvironment);
            }
        }
    }

    public static Map<String, Object> withEnvironment(@Nullable ToolContext toolContext, long environmentId) {
        Map<String, Object> forwardedContext = new HashMap<>();

        if (toolContext != null) {
            forwardedContext.putAll(toolContext.getContext());
        }

        forwardedContext.put(TOOL_CONTEXT_ENVIRONMENT_ID_KEY, environmentId);
        forwardedContext.putAll(
            AgentToolInvocationContext.builder()
                .environmentId(environmentId)
                .build()
                .toToolContext());

        return forwardedContext;
    }

    private static @Nullable Long asLong(@Nullable Object value) {
        if (value == null) {
            return null;
        }

        if (value instanceof Number numberValue) {
            return numberValue.longValue();
        }

        if (value instanceof String stringValue && !stringValue.isBlank()) {
            try {
                return Long.parseLong(stringValue);
            } catch (NumberFormatException exception) {
                log.warn("Ignoring malformed numeric tool context value '{}'", stringValue);

                return null;
            }
        }

        Class<?> valueClass = value.getClass();

        log.warn("Ignoring tool context value of unsupported type {}", valueClass.getName());

        return null;
    }

    private static @Nullable Object getContextValue(@Nullable ToolContext toolContext, String key) {
        if (toolContext == null) {
            return null;
        }

        Map<String, Object> map = toolContext.getContext();

        return map == null ? null : map.get(key);
    }

    private static Environment toEnvironment(String requestedEnvironment) {
        for (Environment environment : Environment.values()) {
            if (environment.name()
                .equals(requestedEnvironment.toUpperCase(Locale.ROOT))) {
                return environment;
            }
        }

        throw new UnknownEnvironmentException(
            "Unknown environment '" + requestedEnvironment + "'. Supported: DEVELOPMENT, STAGING, PRODUCTION");
    }
}
