/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.domain.AppUserAuthMode;
import com.bytechef.ee.automation.app.dto.AppPreviewDTO;
import com.bytechef.ee.automation.app.dto.AppSecretKeyDTO;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import com.bytechef.ee.automation.app.needs.AppPreviewChoices;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppPreviewFacade {

    AppPreviewDTO getPreview(long appId);

    AppPreviewDTO setChoices(long appId, AppNeedChoices choices, @Nullable Long workflowProjectDeploymentId);

    AppPreviewDTO setChoices(long appId, AppPreviewChoices previewChoices);

    AppSecretKeyDTO rotateKey(long appId);

    AppPreviewDTO updateUserAuth(long appId, AppUserAuthMode userAuthMode);
}
