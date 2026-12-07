/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.audit;

import com.bytechef.ee.platform.component.rule.domain.ComponentRuleSettings;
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
public class ComponentRuleSettingsAuditMapper implements AuditMapper {

    private static final String COMPONENT_RULE_SETTINGS = "componentRuleSettings";
    private static final String WORKSPACE_ID = "workspaceId";

    @Override
    public Map<String, String> map(AuditInvocation auditInvocation) {
        Map<String, String> data = new LinkedHashMap<>();

        if (auditInvocation.argument(WORKSPACE_ID) instanceof Long workspaceId) {
            data.put("scope", "workspace");
            data.put(WORKSPACE_ID, String.valueOf(workspaceId));
        } else {
            data.put("scope", "platform");
        }

        if (auditInvocation.argument(COMPONENT_RULE_SETTINGS) instanceof ComponentRuleSettings componentRuleSettings) {
            data.put("action", "updated");
            data.put("observeMode", String.valueOf(componentRuleSettings.observeMode()));
            data.put("approvalExpiresInHours", String.valueOf(componentRuleSettings.approvalExpiresInHours()));
        } else {
            data.put("action", "reset");
        }

        return data;
    }
}
