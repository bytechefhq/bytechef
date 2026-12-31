/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.dto.AppDraftDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanNamesDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanReviewDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSummaryDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppWorkflowDeploymentDTO;
import com.bytechef.ee.automation.app.dto.WantedAppNeedsDTO;
import java.util.List;
import java.util.Map;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ByteChefAppBuilderFacade {

    ByteChefAppBuilderStateDTO createApp(long workspaceId, ByteChefAppPlanDTO plan);

    AppDraftDTO createProposedApp(long workspaceId, WantedAppNeedsDTO wantedNeeds);

    ByteChefAppWorkflowDeploymentDTO deployWorkflows(long appId, Map<String, String> workflowUuids);

    List<ByteChefAppSummaryDTO> getApps(long workspaceId);

    ByteChefAppBuilderStateDTO getState(long appId);

    ByteChefAppPlanNamesDTO getChangedPlanNames(long workspaceId, long appId, ByteChefAppPlanDTO plan);

    ByteChefAppPlanNamesDTO getNewPlanNames(long workspaceId, ByteChefAppPlanDTO plan);

    AppDraftDTO proposeNeeds(
        long appId, WantedAppNeedsDTO wantedNeeds, String expectedNeedsSha256, String expectedPlanSha256);

    ByteChefAppPlanReviewDTO reviewChangedPlan(
        long workspaceId, long appId, ByteChefAppPlanDTO plan, String expectedPlanSha256);

    ByteChefAppPlanReviewDTO reviewNewPlan(long workspaceId, ByteChefAppPlanDTO plan);

    ByteChefAppBuilderStateDTO updatePlan(long appId, ByteChefAppPlanDTO plan, String expectedPlanSha256);
}
