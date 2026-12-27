/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.workspaceprompt.audit;

import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.audit.AuditInvocation;
import com.bytechef.platform.audit.AuditMapper;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class WorkspaceSystemPromptAuditMapper implements AuditMapper {

    private static final String PROMPT = "prompt";
    private static final String WORKSPACE_ID = "workspaceId";

    @Override
    public Map<String, String> map(AuditInvocation auditInvocation) {
        Map<String, String> data = new LinkedHashMap<>();

        data.put(WORKSPACE_ID, String.valueOf(auditInvocation.argument(WORKSPACE_ID)));

        if (auditInvocation.argument(PROMPT) instanceof String prompt && !prompt.isBlank()) {
            data.put("action", "updated");
        } else {
            data.put("action", "cleared");
        }

        return data;
    }
}
