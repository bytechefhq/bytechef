/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.domain;

import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record WorkflowChatRequestUpdate(
    List<String> closedResumeIds, List<String> openResumeIds, List<String> workingResumeIds) {

    public WorkflowChatRequestUpdate {
        closedResumeIds = List.copyOf(closedResumeIds);
        openResumeIds = List.copyOf(openResumeIds);
        workingResumeIds = List.copyOf(workingResumeIds);
    }
}
