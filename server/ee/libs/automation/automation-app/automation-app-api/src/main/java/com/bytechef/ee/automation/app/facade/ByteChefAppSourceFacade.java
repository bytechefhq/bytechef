/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDiffDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceStateDTO;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ByteChefAppSourceFacade {

    @Nullable
    ByteChefAppSourceDiffDTO getDraftDiff(long appId);

    ByteChefAppSourceDTO getRunnableDraft(long appInstanceId);

    ByteChefAppSourceStateDTO getSourceState(long appInstanceId);

    String saveSource(long appId, String source, @Nullable String expectedSha256);

    void setDraft(long appId, long assetFileId);

    String undo(long appId, String expectedSha256);
}
