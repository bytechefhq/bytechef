/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDiffDTO;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ByteChefAppSourceFacade {

    void accept(long appId, String sha256);

    @Nullable
    ByteChefAppSourceDiffDTO getDraftDiff(long appId);

    ByteChefAppSourceDTO getRunnableDraft(long appInstanceId);

    void setDraft(long appId, long assetFileId);
}
