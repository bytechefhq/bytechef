/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.dto.AppDeploymentDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDTO;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ByteChefAppPublishFacade {

    ByteChefAppSourceDTO getPublishedSource(long appInstanceId);

    AppDeploymentDTO publish(long appInstanceId, String versionName, String acceptedSha256);
}
