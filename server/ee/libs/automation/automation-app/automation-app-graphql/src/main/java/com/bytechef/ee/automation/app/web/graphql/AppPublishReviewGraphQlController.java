/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.graphql;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.ee.automation.app.dto.AppPublishReviewDTO;
import com.bytechef.ee.automation.app.facade.AppPublishReviewFacade;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.springframework.graphql.data.method.annotation.Argument;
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
class AppPublishReviewGraphQlController {

    private final AppPublishReviewFacade appPublishReviewFacade;

    @SuppressFBWarnings("EI")
    AppPublishReviewGraphQlController(AppPublishReviewFacade appPublishReviewFacade) {
        this.appPublishReviewFacade = appPublishReviewFacade;
    }

    @QueryMapping
    public int appsLeavingDraftCount(@Argument long projectId, @Argument int projectVersion) {
        return appPublishReviewFacade.countAppsLeavingDraft(projectId, projectVersion);
    }

    @QueryMapping
    public List<AppPublishReviewDTO> projectAppPublishReview(@Argument long projectId) {
        return appPublishReviewFacade.review(projectId);
    }
}
