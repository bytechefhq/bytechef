/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool;

import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.platform.configuration.domain.Environment;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class DevelopmentTabUtils {

    private static final String DEVELOPMENT_ONLY_MESSAGE =
        "%s can be opened only in the Development environment, and this chat is in another one. Find the project's " +
            "deployment with listProjectDeployments and show it with openProjectDeploymentTab instead, or tell the " +
            "user to switch to Development.";

    private DevelopmentTabUtils() {
    }

    static String getDevelopmentOnlyMessage(String pluralLabel) {
        return DEVELOPMENT_ONLY_MESSAGE.formatted(pluralLabel);
    }

    static boolean isDevelopment(@Nullable AgentToolInvocationContext invocationContext) {
        return invocationContext == null ||
            invocationContext.resolveEnvironmentOrDefault() == Environment.DEVELOPMENT.ordinal();
    }
}
