/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.component.connecteduserworkflow.action;

import com.bytechef.ee.embedded.configuration.dto.ConnectedUserWorkflowResultDTO;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class ConnectedUserWorkflowResults {

    private ConnectedUserWorkflowResults() {
    }

    static Map<String, Object> toMap(ConnectedUserWorkflowResultDTO connectedUserWorkflowResultDTO) {
        Map<String, Object> result = new LinkedHashMap<>();

        result.put("message", connectedUserWorkflowResultDTO.message());

        if (connectedUserWorkflowResultDTO.workflowUuid() != null) {
            result.put("workflowUuid", connectedUserWorkflowResultDTO.workflowUuid());
        }

        if (connectedUserWorkflowResultDTO.confirmationToken() != null) {
            result.put("confirmationToken", connectedUserWorkflowResultDTO.confirmationToken());
        }

        return result;
    }
}
