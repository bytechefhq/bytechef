/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppKeyAccessTest {

    @Test
    void testEnabledRowOfADraftOrActiveAppIsAllowed() {
        assertThat(AppKeyAccess.isAllowed(AppStatus.DRAFT, deployedRow(true, true, true))).isTrue();
        assertThat(AppKeyAccess.isAllowed(AppStatus.ACTIVE, deployedRow(true, true, true))).isTrue();
    }

    @Test
    void testSuspendedOrArchivedAppIsRejected() {
        for (AppStatus appStatus : List.of(AppStatus.SUSPENDED, AppStatus.ARCHIVED)) {
            assertThat(AppKeyAccess.isAllowed(appStatus, deployedRow(true, true, true))).isFalse();
            assertThat(AppKeyAccess.isAllowed(appStatus, preview(true))).isFalse();
        }
    }

    @Test
    void testARowThatIsOffOrWhoseDeploymentIsOffOrWhoseVersionHasNoAppIsRejected() {
        for (AppStatus appStatus : AppStatus.values()) {
            assertThat(AppKeyAccess.isAllowed(appStatus, deployedRow(false, true, true))).isFalse();
            assertThat(AppKeyAccess.isAllowed(appStatus, deployedRow(true, false, true))).isFalse();
            assertThat(AppKeyAccess.isAllowed(appStatus, deployedRow(true, true, false))).isFalse();
        }
    }

    @Test
    void testThePreviewIsAllowedWhileTheAppIsInTheDraft() {
        assertThat(AppKeyAccess.isAllowed(AppStatus.DRAFT, preview(true))).isTrue();
        assertThat(AppKeyAccess.isAllowed(AppStatus.ACTIVE, preview(false))).isFalse();
    }

    private static AppInstance deployedRow(boolean enabled, boolean projectDeploymentEnabled, boolean inVersion) {
        AppInstance appInstance = new AppInstance();

        appInstance.setEnabled(enabled);
        appInstance.setInVersion(inVersion);
        appInstance.setProjectDeploymentEnabled(projectDeploymentEnabled);
        appInstance.setProjectDeploymentId(1L);

        return appInstance;
    }

    private static AppInstance preview(boolean inDraft) {
        AppInstance appInstance = new AppInstance();

        appInstance.setEnabled(true);
        appInstance.setInVersion(inDraft);
        appInstance.setProjectDeploymentEnabled(true);

        return appInstance;
    }
}
