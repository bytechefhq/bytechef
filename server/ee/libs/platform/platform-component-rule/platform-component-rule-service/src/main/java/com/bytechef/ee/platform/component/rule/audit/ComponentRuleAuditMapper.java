/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.audit;

import com.bytechef.ee.platform.component.rule.domain.ComponentRule;
import com.bytechef.ee.platform.component.rule.domain.ComponentRuleApprovalChannel;
import com.bytechef.ee.platform.component.rule.service.ComponentRuleService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.audit.AuditInvocation;
import com.bytechef.platform.audit.AuditMapper;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class ComponentRuleAuditMapper implements AuditMapper {

    private static final String ACTION_CREATED = "created";
    private static final String ACTION_DELETED = "deleted";
    private static final String ACTION_UPDATED = "updated";
    private static final String COMPONENT_RULE = "componentRule";
    private static final String ID = "id";

    private final ComponentRuleService componentRuleService;

    @SuppressFBWarnings("EI")
    public ComponentRuleAuditMapper(ComponentRuleService componentRuleService) {
        this.componentRuleService = componentRuleService;
    }

    @Override
    public @Nullable Object capture(AuditInvocation auditInvocation) {
        if (auditInvocation.argument(COMPONENT_RULE) instanceof ComponentRule componentRule) {
            return componentRule.getId() == null ? ACTION_CREATED : ACTION_UPDATED;
        }

        if (auditInvocation.argument(ID) instanceof Long id) {
            return fetchComponentRule(id);
        }

        return null;
    }

    @Override
    public Map<String, String> map(AuditInvocation auditInvocation) {
        Map<String, String> data = new LinkedHashMap<>();

        if (auditInvocation.argument(ID) instanceof Long id) {
            data.put("action", ACTION_DELETED);
            data.put("ruleId", String.valueOf(id));

            if (auditInvocation.captured() instanceof ComponentRule componentRule) {
                putComponentRule(data, componentRule);
            }

            return data;
        }

        if (auditInvocation.captured() instanceof String action) {
            data.put("action", action);
        }

        if (auditInvocation.result() instanceof ComponentRule componentRule) {
            data.put("ruleId", String.valueOf(componentRule.getId()));

            putComponentRule(data, componentRule);
        } else if (auditInvocation.argument(COMPONENT_RULE) instanceof ComponentRule componentRule) {
            Long id = componentRule.getId();

            if (id != null) {
                data.put("ruleId", String.valueOf(id));
            }

            putComponentRule(data, componentRule);
        }

        return data;
    }

    private @Nullable ComponentRule fetchComponentRule(long id) {
        try {
            return componentRuleService.getComponentRule(id);
        } catch (ConfigurationException configurationException) {
            return null;
        }
    }

    private static void putComponentRule(Map<String, String> data, ComponentRule componentRule) {
        data.put("componentName", componentRule.getComponentName());

        String toolName = componentRule.getToolName();

        if (toolName != null) {
            data.put("toolName", toolName);
        }

        Long workspaceId = componentRule.getWorkspaceId();

        if (workspaceId != null) {
            data.put("workspaceId", String.valueOf(workspaceId));
        }

        ComponentRule.RulePhase rulePhase = componentRule.getPhase();

        data.put("phase", rulePhase.name());

        ComponentRule.RuleAction ruleAction = componentRule.getRuleAction();

        data.put("ruleAction", ruleAction.name());
        data.put("enabled", String.valueOf(componentRule.isEnabled()));
        data.put("strict", String.valueOf(componentRule.isStrict()));

        List<ComponentRuleApprovalChannel> approvalChannels = componentRule.getApprovalChannels();

        if (!approvalChannels.isEmpty()) {
            data.put(
                "approvalChannels",
                approvalChannels.stream()
                    .map(approvalChannel -> approvalChannel.componentName() + "/" +
                        approvalChannel.clusterElementName())
                    .collect(Collectors.joining(",")));
        }
    }
}
