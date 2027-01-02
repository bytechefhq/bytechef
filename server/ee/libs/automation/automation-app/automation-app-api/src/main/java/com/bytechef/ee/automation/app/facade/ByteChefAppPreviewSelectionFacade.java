/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewSelectionDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSelectedPartDTO;
import java.util.Optional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ByteChefAppPreviewSelectionFacade {

    void clearSelection(long appInstanceId);

    Optional<ByteChefAppSelectedPartDTO> fetchSelectedPart(long appId);

    Optional<ByteChefAppPreviewSelectionDTO> fetchSelection(long appInstanceId);

    ByteChefAppPreviewSelectionDTO select(long appInstanceId, ByteChefAppPreviewSelectionDTO selection);
}
