/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.dto;

import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record ProjectPullResultDTO(boolean published, List<String> publishBlockers) {

    public ProjectPullResultDTO {
        publishBlockers = List.copyOf(publishBlockers);
    }
}
