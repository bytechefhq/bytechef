/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppUserAuthMode;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.security.AppInstanceClients;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class AppInstanceByteChefRules {

    private AppInstanceByteChefRules() {
    }

    static void checkBindingsEditable(AppInstance appInstance) {
        if (appInstance.getHostingTarget() == AppHostingTarget.BYTECHEF &&
            appInstance.getEnvironment() != Environment.DEVELOPMENT) {

            throw new ConfigurationException(
                ("The bindings of app instance %s change only in the Development environment; publish a version there "
                    + "and promote it").formatted(appInstance.getId()),
                AppErrorType.APP_OPERATION_DEVELOPMENT_ONLY);
        }
    }

    static void checkByteChef(AppInstance appInstance, String operation) {
        if (appInstance.getHostingTarget() != AppHostingTarget.BYTECHEF) {
            throw newNotAllowedException(
                "App instance %s is not run by ByteChef and cannot have %s".formatted(appInstance.getId(), operation));
        }
    }

    static void checkHostingTargetChange(AppInstance appInstance, @Nullable AppHostingTarget hostingTarget) {
        if (hostingTarget == null || hostingTarget == appInstance.getHostingTarget()) {
            return;
        }

        if (hostingTarget == AppHostingTarget.BYTECHEF || appInstance.getHostingTarget() == AppHostingTarget.BYTECHEF) {
            throw newNotAllowedException(
                "The hosting target of app instance %s cannot change to or from BYTECHEF"
                    .formatted(appInstance.getId()));
        }
    }

    static void checkNotByteChef(AppInstance appInstance, String operation) {
        if (appInstance.getHostingTarget() == AppHostingTarget.BYTECHEF) {
            throw newNotAllowedException(
                "App instance %s is run by ByteChef and cannot have %s".formatted(appInstance.getId(), operation));
        }
    }

    static void checkVersionCreation(long appId, List<AppInstance> appInstances) {
        boolean runByByteChef = !appInstances.isEmpty() && appInstances.stream()
            .allMatch(appInstance -> appInstance.getHostingTarget() == AppHostingTarget.BYTECHEF);

        if (runByByteChef) {
            throw newNotAllowedException(
                "App %s is run by ByteChef and gets its versions by publishing".formatted(appId));
        }
    }

    static void checkUserAuthMode(AppInstance appInstance, AppUserAuthMode userAuthMode) {
        if (appInstance.getHostingTarget() == AppHostingTarget.BYTECHEF && userAuthMode != AppUserAuthMode.REQUIRED) {
            throw newNotAllowedException(
                "App instance %s is run by ByteChef and always requires its users to sign in"
                    .formatted(appInstance.getId()));
        }
    }

    static AppUserAuthMode resolveUserAuthMode(
        AppHostingTarget hostingTarget, @Nullable AppUserAuthMode userAuthMode,
        AppInstanceClients appInstanceClients) {

        if (hostingTarget == AppHostingTarget.BYTECHEF) {
            return AppUserAuthMode.REQUIRED;
        }

        AppUserAuthMode resolvedUserAuthMode =
            userAuthMode == null ? appInstanceClients.getDefaultUserAuthMode() : userAuthMode;

        appInstanceClients.checkAvailable(resolvedUserAuthMode);

        return resolvedUserAuthMode;
    }

    private static ConfigurationException newNotAllowedException(String message) {
        return new ConfigurationException(message, AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED);
    }
}
