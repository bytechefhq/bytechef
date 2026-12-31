/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.dto;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.domain.AppNeedsProposal;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record AppNeedsProposalDTO(
    String proposedBy, Instant proposedDate, ByteChefAppPlanDTO plan, @Nullable Long workflowProjectDeploymentId) {

    public static AppNeedsProposalDTO of(AppNeedsProposal appNeedsProposal) {
        return new AppNeedsProposalDTO(
            appNeedsProposal.getCreatedBy(), appNeedsProposal.getCreatedDate(),
            JsonUtils.read(appNeedsProposal.getPlan(), ByteChefAppPlanDTO.class),
            appNeedsProposal.getWorkflowProjectDeploymentId());
    }
}
