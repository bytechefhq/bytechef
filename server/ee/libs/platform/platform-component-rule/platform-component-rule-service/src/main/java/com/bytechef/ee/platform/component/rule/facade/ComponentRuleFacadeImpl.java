/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.facade;

import com.bytechef.ee.platform.component.rule.audit.ComponentRuleAuditEvents;
import com.bytechef.ee.platform.component.rule.audit.ComponentRuleAuditMapper;
import com.bytechef.ee.platform.component.rule.audit.ComponentRuleSettingsAuditMapper;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule;
import com.bytechef.ee.platform.component.rule.domain.ComponentRuleSettings;
import com.bytechef.ee.platform.component.rule.service.ComponentRuleService;
import com.bytechef.ee.platform.component.rule.service.ComponentRuleSettingsService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.security.constant.AuthorityConstants;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnEEVersion
@SuppressFBWarnings("EI")
public class ComponentRuleFacadeImpl implements ComponentRuleFacade {

    private final ComponentRuleService componentRuleService;
    private final ComponentRuleSettingsService componentRuleSettingsService;

    public ComponentRuleFacadeImpl(
        ComponentRuleService componentRuleService, ComponentRuleSettingsService componentRuleSettingsService) {

        this.componentRuleService = componentRuleService;
        this.componentRuleSettingsService = componentRuleSettingsService;
    }

    @Override
    @Audited(event = ComponentRuleAuditEvents.COMPONENT_RULE_CHANGED, mapper = ComponentRuleAuditMapper.class)
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public void deleteComponentRule(long id) {
        componentRuleService.deleteComponentRule(id);
    }

    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public List<ComponentRule> getComponentRules(@Nullable String componentName, @Nullable Long workspaceId) {
        List<ComponentRule> componentRules = componentName == null
            ? componentRuleService.getComponentRules()
            : componentRuleService.getComponentRules(componentName);

        if (workspaceId == null) {
            return componentRules;
        }

        return componentRules.stream()
            .filter(componentRule -> componentRule.appliesToWorkspace(workspaceId))
            .toList();
    }

    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public ComponentRuleSettings getSettings(@Nullable Long workspaceId) {
        return componentRuleSettingsService.getSettings(workspaceId);
    }

    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public boolean isSettingsInherited(@Nullable Long workspaceId) {
        if (workspaceId == null) {
            return false;
        }

        Optional<ComponentRuleSettings> workspaceOverrideOptional = componentRuleSettingsService.fetchWorkspaceOverride(
            workspaceId);

        return workspaceOverrideOptional.isEmpty();
    }

    @Override
    @Audited(
        event = ComponentRuleAuditEvents.COMPONENT_RULE_SETTINGS_UPDATED,
        mapper = ComponentRuleSettingsAuditMapper.class)
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public ComponentRuleSettings resetSettings(long workspaceId) {
        componentRuleSettingsService.deleteWorkspaceOverride(workspaceId);

        return componentRuleSettingsService.getSettings(workspaceId);
    }

    @Override
    @Audited(event = ComponentRuleAuditEvents.COMPONENT_RULE_CHANGED, mapper = ComponentRuleAuditMapper.class)
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public ComponentRule saveComponentRule(ComponentRule componentRule) {
        return componentRuleService.saveComponentRule(componentRule);
    }

    @Override
    @Audited(
        event = ComponentRuleAuditEvents.COMPONENT_RULE_SETTINGS_UPDATED,
        mapper = ComponentRuleSettingsAuditMapper.class)
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public ComponentRuleSettings saveSettings(
        ComponentRuleSettings componentRuleSettings, @Nullable Long workspaceId) {

        return componentRuleSettingsService.saveSettings(componentRuleSettings, workspaceId);
    }
}
