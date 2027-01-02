/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.dto;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
public record ConfirmedNeedsDTO(long appInstanceId, List<ConfirmedNeedDTO> needs) {

    @SuppressFBWarnings("EI")
    public record ConfirmedNeedDTO(
        String kind, String key, String needHash, Map<String, ?> need, @Nullable Long fillingId,
        boolean usedByLiveVersion, boolean coveredByOtherRow, List<String> movedLinkColumns,
        List<Map<String, ?>> liveNeeds) {
    }
}
