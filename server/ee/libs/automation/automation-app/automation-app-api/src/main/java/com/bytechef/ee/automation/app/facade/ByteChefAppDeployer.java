/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.dto.AppDeploymentDTO;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ByteChefAppDeployer {

    void checkBindingsUnchanged(
        AppInstance appInstance, AppVersion appVersion, String appInstanceLabel, String recovery);

    void checkPublished(AppInstance appInstance, AppVersion appVersion);

    AppDeploymentDTO deploy(AppInstance appInstance, AppVersion appVersion);

    AppDeploymentDTO rollback(long appInstanceId, long appVersionId);
}
