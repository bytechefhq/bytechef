/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.graphql;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppPreviewFacade;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import com.bytechef.ee.automation.app.needs.AppPreviewChoices;
import com.bytechef.ee.automation.app.web.graphql.AppConfirmedNeedsGraphQlController.AppNeedChoicesInput;
import com.bytechef.exception.ConfigurationException;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppPreviewGraphQlControllerTest {

    private static final long APP_ID = 5L;

    private AppPreviewFacade appPreviewFacade;
    private AppPreviewGraphQlController controller;

    @BeforeEach
    void beforeEach() {
        appPreviewFacade = mock(AppPreviewFacade.class);

        when(appPreviewFacade.setChoices(eq(APP_ID), any(AppPreviewChoices.class))).thenThrow(
            new ConfigurationException("Changed", AppErrorType.APP_NEEDS_CHANGED));

        controller = new AppPreviewGraphQlController(appPreviewFacade);
    }

    @Test
    void testTheHashAndTheChosenWorkflowDeploymentReachTheFacade() {
        assertChoices(12L, "shown", new AppPreviewChoices(AppNeedChoices.empty(), 12L, false, "shown"));
    }

    @Test
    void testAWorkflowDeploymentLeftOutIsKept() {
        assertChoices(null, "shown", new AppPreviewChoices(AppNeedChoices.empty(), null, true, "shown"));
    }

    private void assertChoices(
        @Nullable Long workflowProjectDeploymentId, String acceptedNeedsSha256, AppPreviewChoices previewChoices) {

        AppNeedChoicesInput choices = new AppNeedChoicesInput(
            List.of(), List.of(), List.of(), List.of(), List.of());

        assertThatThrownBy(
            () -> controller.setAppPreviewChoices(APP_ID, choices, workflowProjectDeploymentId, acceptedNeedsSha256))
                .isInstanceOf(ConfigurationException.class);

        verify(appPreviewFacade).setChoices(APP_ID, previewChoices);
    }
}
