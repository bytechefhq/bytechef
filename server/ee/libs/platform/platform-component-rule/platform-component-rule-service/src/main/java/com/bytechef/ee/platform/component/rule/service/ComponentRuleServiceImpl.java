/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.service;

import com.bytechef.ee.platform.component.rule.ComponentRuleErrorType;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RuleAction;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RulePhase;
import com.bytechef.ee.platform.component.rule.repository.ComponentRuleRepository;
import com.bytechef.ee.platform.component.rule.util.ComponentRuleConditionUtils;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.stream.StreamSupport;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class ComponentRuleServiceImpl implements ComponentRuleService {

    private final ComponentRuleRepository componentRuleRepository;
    private final Evaluator evaluator;

    @SuppressFBWarnings("EI")
    public ComponentRuleServiceImpl(ComponentRuleRepository componentRuleRepository, Evaluator evaluator) {
        this.componentRuleRepository = componentRuleRepository;
        this.evaluator = evaluator;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ComponentRule> getComponentRules() {
        return StreamSupport.stream(
            componentRuleRepository.findAll()
                .spliterator(),
            false)
            .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ComponentRule> getComponentRules(String componentName) {
        return componentRuleRepository.findAllByComponentName(componentName);
    }

    @Override
    @Transactional(readOnly = true)
    public ComponentRule getComponentRule(long id) {
        return componentRuleRepository.findById(id)
            .orElseThrow(
                () -> new ConfigurationException(
                    "Component rule with id " + id + " does not exist.",
                    ComponentRuleErrorType.COMPONENT_RULE_NOT_FOUND));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ComponentRule> getEnabledComponentRules(String componentName, @Nullable Long workspaceId) {
        return componentRuleRepository.findAllEnabledForWorkspace(componentName, workspaceId);
    }

    @Override
    public ComponentRule saveComponentRule(ComponentRule componentRule) {
        if (componentRule.getPhase() == RulePhase.AFTER && componentRule.getRuleAction() == RuleAction.BLOCK) {
            throw new ConfigurationException(
                "A rule evaluated in the AFTER phase cannot BLOCK — the action has already run. Use TAG instead.",
                ComponentRuleErrorType.BLOCK_AFTER_UNSUPPORTED);
        }

        if (componentRule.getPhase() == RulePhase.AFTER &&
            componentRule.getRuleAction() == RuleAction.REQUIRE_APPROVAL) {

            throw new ConfigurationException(
                "A rule evaluated in the AFTER phase cannot require approval — the tool has already run. Use TAG " +
                    "instead.",
                ComponentRuleErrorType.APPROVAL_AFTER_UNSUPPORTED);
        }

        validateCondition(componentRule.getCondition());

        Long id = componentRule.getId();

        if (id == null) {
            return componentRuleRepository.save(componentRule);
        }

        ComponentRule persistedComponentRule = componentRuleRepository.findById(id)
            .orElseThrow(
                () -> new ConfigurationException(
                    "Component rule with id " + id + " does not exist.",
                    ComponentRuleErrorType.COMPONENT_RULE_NOT_FOUND));

        persistedComponentRule.setComponentName(componentRule.getComponentName());
        persistedComponentRule.setToolName(componentRule.getToolName());
        persistedComponentRule.setWorkspaceId(componentRule.getWorkspaceId());
        persistedComponentRule.setPhase(componentRule.getPhase());
        persistedComponentRule.setRuleAction(componentRule.getRuleAction());
        persistedComponentRule.setCondition(componentRule.getCondition());
        persistedComponentRule.setDescription(componentRule.getDescription());
        persistedComponentRule.setEnabled(componentRule.isEnabled());
        persistedComponentRule.setStrict(componentRule.isStrict());

        return componentRuleRepository.save(persistedComponentRule);
    }

    @Override
    public void deleteComponentRule(long id) {
        componentRuleRepository.deleteById(id);
    }

    private void validateCondition(String condition) {
        if (StringUtils.isBlank(condition)) {
            throw new ConfigurationException(
                "A rule condition must not be empty.", ComponentRuleErrorType.INVALID_CONDITION);
        }

        String conditionError = ComponentRuleConditionUtils.findConditionError(evaluator, condition);

        if (conditionError != null) {
            throw new ConfigurationException(
                "The rule condition is not a valid expression: " + conditionError,
                ComponentRuleErrorType.INVALID_CONDITION);
        }
    }
}
