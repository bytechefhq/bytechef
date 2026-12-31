/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.dto;

import java.util.Map;
import java.util.Set;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record WorkspaceScimGroupsDTO(Map<Long, String> scimGroupNames, Set<Long> memberUserIds) {

    public WorkspaceScimGroupsDTO {
        scimGroupNames = Map.copyOf(scimGroupNames);
        memberUserIds = Set.copyOf(memberUserIds);
    }
}
