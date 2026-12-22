/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanReviewDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSummaryDTO;
import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ByteChefAppBuilderFacade {

    ByteChefAppBuilderStateDTO createApp(long workspaceId, ByteChefAppPlanDTO plan);

    List<ByteChefAppSummaryDTO> getApps(long workspaceId);

    ByteChefAppBuilderStateDTO getState(long appId);

    ByteChefAppPlanReviewDTO reviewChangedPlan(long appId, ByteChefAppPlanDTO plan);

    ByteChefAppPlanReviewDTO reviewNewPlan(long workspaceId, ByteChefAppPlanDTO plan);
}
