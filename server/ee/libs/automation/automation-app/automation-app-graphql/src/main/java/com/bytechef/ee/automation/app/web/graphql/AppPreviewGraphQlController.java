/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.graphql;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.ee.automation.app.domain.AppUserAuthMode;
import com.bytechef.ee.automation.app.dto.AppPreviewDTO;
import com.bytechef.ee.automation.app.facade.AppPreviewFacade;
import com.bytechef.ee.automation.app.needs.AppPreviewChoices;
import com.bytechef.ee.automation.app.web.graphql.AppConfirmedNeedsGraphQlController.AppConfirmedNeedsResponse;
import com.bytechef.ee.automation.app.web.graphql.AppConfirmedNeedsGraphQlController.AppNeedChoicesInput;
import com.bytechef.ee.automation.app.web.graphql.AppGraphQlMapper.AppInstanceResponse;
import com.bytechef.ee.automation.app.web.graphql.AppGraphQlMapper.AppInstanceSecretKeyResponse;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Controller
@ConditionalOnEEVersion
@ConditionalOnCoordinator
class AppPreviewGraphQlController {

    private final AppPreviewFacade appPreviewFacade;

    @SuppressFBWarnings("EI")
    AppPreviewGraphQlController(AppPreviewFacade appPreviewFacade) {
        this.appPreviewFacade = appPreviewFacade;
    }

    @QueryMapping
    public AppPreviewResponse appPreview(@Argument long appId) {
        return toResponse(appPreviewFacade.getPreview(appId));
    }

    @MutationMapping
    public AppInstanceSecretKeyResponse rotateAppPreviewKey(@Argument long appId) {
        return AppGraphQlMapper.toResponse(appPreviewFacade.rotateKey(appId));
    }

    @MutationMapping
    public AppPreviewResponse setAppPreviewChoices(
        @Argument long appId, @Argument AppNeedChoicesInput choices,
        @Argument @Nullable Long workflowProjectDeploymentId, @Argument @Nullable String acceptedNeedsSha256) {

        return toResponse(
            appPreviewFacade.setChoices(
                appId,
                new AppPreviewChoices(
                    AppConfirmedNeedsGraphQlController.toNeedChoices(choices), workflowProjectDeploymentId,
                    workflowProjectDeploymentId == null, acceptedNeedsSha256)));
    }

    @MutationMapping
    public AppPreviewResponse updateAppPreviewUserAuth(@Argument long appId, @Argument AppUserAuthMode userAuthMode) {
        return toResponse(appPreviewFacade.updateUserAuth(appId, userAuthMode));
    }

    private static AppPreviewResponse toResponse(AppPreviewDTO appPreview) {
        return new AppPreviewResponse(
            AppGraphQlMapper.toResponse(appPreview.appInstance()), appPreview.workflowProjectDeploymentId(),
            AppConfirmedNeedsGraphQlController.toResponse(appPreview.choices()), appPreview.missingNeeds());
    }

    @SuppressFBWarnings("EI")
    public record AppPreviewResponse(
        AppInstanceResponse appInstance, @Nullable Long workflowProjectDeploymentId,
        AppConfirmedNeedsResponse choices, List<String> missingNeeds) {
    }
}
