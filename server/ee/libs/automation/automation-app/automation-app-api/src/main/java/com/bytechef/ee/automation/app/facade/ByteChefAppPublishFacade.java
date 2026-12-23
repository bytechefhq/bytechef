/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.dto.ByteChefAppPublishSourceDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDTO;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ByteChefAppPublishFacade {

    ByteChefAppPublishSourceDTO getPublishSource(long appId);

    ByteChefAppSourceDTO getPublishedSource(long appInstanceId);
}
