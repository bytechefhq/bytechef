/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.guardrails.audit;

import com.bytechef.ee.platform.ai.guardrails.domain.WorkspaceGuardrailsSettings;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.audit.AuditInvocation;
import com.bytechef.platform.audit.AuditMapper;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class WorkspaceGuardrailsAuditMapper implements AuditMapper {

    private static final String SETTINGS = "settings";
    private static final String WORKSPACE_ID = "workspaceId";

    @Override
    public Map<String, String> map(AuditInvocation auditInvocation) {
        Map<String, String> data = new LinkedHashMap<>();

        data.put(WORKSPACE_ID, String.valueOf(auditInvocation.argument(WORKSPACE_ID)));

        if (auditInvocation.argument(SETTINGS) instanceof WorkspaceGuardrailsSettings settings) {
            List<String> blockedTerms = settings.blockedTerms();

            data.put("redactPii", String.valueOf(settings.redactPii()));
            data.put("redactSecrets", String.valueOf(settings.redactSecrets()));
            data.put("scanResponses", String.valueOf(settings.scanResponses()));
            data.put("blockedTermCount", String.valueOf(blockedTerms.size()));
            data.put("blockingMode", String.valueOf(settings.blockingMode()));
        }

        return data;
    }
}
