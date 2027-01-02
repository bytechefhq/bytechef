/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.domain.AppUserAuthMode;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.security.AppInstanceClients;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.Map;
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
                "The bindings of app instance %s change only in the Development environment".formatted(
                    appInstance.getId()),
                AppErrorType.APP_OPERATION_DEVELOPMENT_ONLY);
        }
    }

    static void checkByteChef(AppInstance appInstance, String operation) {
        if (appInstance.getHostingTarget() != AppHostingTarget.BYTECHEF) {
            throw newNotAllowedException(
                "App instance %s is not run by ByteChef and cannot have %s".formatted(appInstance.getId(), operation));
        }
    }

    static void checkGitCommit(App app) {
        if (app.getKind() == AppKind.BYTECHEF) {
            throw newNotAllowedException(
                "App %s is run by ByteChef and cannot have a commit".formatted(app.getId()));
        }
    }

    static void checkHostingTarget(App app, AppHostingTarget hostingTarget) {
        AppKind appKind = app.getKind();

        if (!appKind.supports(hostingTarget)) {
            throw newNotAllowedException(
                "The hosting target %s does not fit app %s of kind %s".formatted(hostingTarget, app.getId(), appKind));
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

    static void checkNeeds(App app, AppNeeds needs) {
        if (app.getKind() == AppKind.BYTECHEF) {
            Map<String, ?> connections = needs.connections();
            Map<String, ?> apiCollections = needs.apiCollections();

            if (!connections.isEmpty() || !apiCollections.isEmpty()) {
                throw newNotAllowedException(
                    "App %s is run by ByteChef and cannot need connections or API collections"
                        .formatted(app.getId()));
            }

            return;
        }

        Map<String, ?> tables = needs.tables();

        if (!tables.isEmpty()) {
            throw newNotAllowedException(
                "App %s is not run by ByteChef and cannot need data tables".formatted(app.getId()));
        }
    }

    static void checkNotByteChef(AppInstance appInstance, String operation) {
        if (appInstance.getHostingTarget() == AppHostingTarget.BYTECHEF) {
            throw newNotAllowedException(
                "App instance %s is run by ByteChef and cannot have %s".formatted(appInstance.getId(), operation));
        }
    }

    static void checkSource(App app) {
        AppKind appKind = app.getKind();

        if (appKind != AppKind.BYTECHEF) {
            throw newNotAllowedException(
                "App %s of kind %s is not run by ByteChef and cannot have a source draft".formatted(
                    app.getId(), appKind));
        }
    }

    static void checkUserAuthMode(AppInstance appInstance, AppUserAuthMode userAuthMode) {
        if (appInstance.getHostingTarget() == AppHostingTarget.BYTECHEF && userAuthMode != AppUserAuthMode.REQUIRED) {
            throw newNotAllowedException(
                "App instance %s is run by ByteChef and always requires its users to sign in"
                    .formatted(appInstance.getId()));
        }
    }

    static AppUserAuthMode resolveDefaultUserAuthMode(
        AppHostingTarget hostingTarget, AppInstanceClients appInstanceClients) {

        if (hostingTarget == AppHostingTarget.BYTECHEF) {
            return AppUserAuthMode.REQUIRED;
        }

        return appInstanceClients.getDefaultUserAuthMode();
    }

    private static ConfigurationException newNotAllowedException(String message) {
        return new ConfigurationException(message, AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED);
    }
}
