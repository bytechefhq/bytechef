/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.tool.componentrule;

import com.bytechef.ai.agent.tool.ToolErrors;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RuleAction;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RulePhase;
import com.bytechef.ee.platform.component.rule.domain.ComponentRuleSettings;
import com.bytechef.ee.platform.component.rule.facade.ComponentRuleFacade;
import com.bytechef.exception.ConfigurationException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Optional;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class UpdateComponentRuleToolCallback implements ToolCallback {

    static final String TOOL_NAME = "updateComponentRule";

    private static final String DESCRIPTION = """
        Change an existing component rule. Call listComponentRules first for its id and current values, show the
        admin what changes and have them confirm it before calling this — this tool writes to the database. Only
        the fields you pass change. A new condition must be validated with proposeComponentRuleCondition first.
        A chat can only change rules of its own level: the organization's Agent Rules page changes rules that apply
        to every workspace, every other place changes the rules of the current workspace. A rule cannot move to
        another component or level; create a new rule instead. Changing ruleAction away from REQUIRE_APPROVAL
        removes the rule's approval channels. Returns the rule's id, appliesTo and observeMode; when observeMode is
        true, tell the admin that a BLOCK or REQUIRE_APPROVAL rule only records the call for now.""";

    private static final String INPUT_SCHEMA =
        """
            {
                "type": "object",
                "properties": {
                    "componentRuleId": {"type": "integer", "description": "The rule's id from listComponentRules"},
                    "toolName": {"type": "string", "description": "The tool the rule governs"},
                    "allTools": {"type": "boolean", "description": "true to govern every tool of the component instead of one"},
                    "phase": {"type": "string", "description": "BEFORE or AFTER"},
                    "ruleAction": {"type": "string", "description": "BLOCK, TAG or REQUIRE_APPROVAL. AFTER rules must be TAG."},
                    "condition": {"type": "string", "description": "The formula body, validated by proposeComponentRuleCondition first"},
                    "description": {"type": "string", "description": "What the rule is for, in plain English. An approval request shows it as the reason, or the condition when it is empty. An empty string removes it."},
                    "enabled": {"type": "boolean", "description": "false switches the rule off without deleting it"},
                    "strict": {"type": "boolean", "description": "Fail closed in the rule dialog: fire when the condition cannot be evaluated"}
                },
                "required": ["componentRuleId"]
            }""";

    private final ComponentRuleFacade componentRuleFacade;
    private final JsonMapper jsonMapper = new JsonMapper();

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public UpdateComponentRuleToolCallback(ComponentRuleFacade componentRuleFacade) {
        this.componentRuleFacade = componentRuleFacade;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return ToolDefinition.builder()
            .name(TOOL_NAME)
            .description(DESCRIPTION)
            .inputSchema(INPUT_SCHEMA)
            .build();
    }

    @Override
    public String call(String toolInput) {
        return call(toolInput, null);
    }

    @Override
    public String call(String toolInput, @Nullable ToolContext toolContext) {
        try {
            UpdateComponentRuleInput input = jsonMapper.readValue(toolInput, UpdateComponentRuleInput.class);

            Long componentRuleId = input.componentRuleId();

            if (componentRuleId == null) {
                return toolError("componentRuleId is required");
            }

            if (input.isEmpty()) {
                return toolError("Pass at least one field to change");
            }

            ComponentRuleScope componentRuleScope = ComponentRuleScope.fetchScope(toolContext);

            if (componentRuleScope == null) {
                return toolError(ComponentRuleScope.UNAVAILABLE_MESSAGE);
            }

            List<ComponentRule> componentRules = componentRuleFacade.getComponentRules(
                null, componentRuleScope.workspaceId());

            Optional<ComponentRule> componentRuleOptional = componentRules.stream()
                .filter(componentRule -> componentRuleId.equals(componentRule.getId()))
                .findFirst();

            if (componentRuleOptional.isEmpty()) {
                return toolError("No component rule with id " + componentRuleId + " was found here");
            }

            ComponentRule componentRule = componentRuleOptional.get();

            if (!componentRuleScope.owns(componentRule)) {
                return toolError(toOtherLevelMessage(componentRule));
            }

            applyInput(input, componentRule);

            ComponentRuleSettings componentRuleSettings = componentRuleFacade.getSettings(
                componentRuleScope.workspaceId());

            ComponentRule savedComponentRule = componentRuleFacade.saveComponentRule(componentRule);

            return jsonMapper.writeValueAsString(
                new UpdateComponentRuleOutput(
                    savedComponentRule.getId(), componentRuleScope.appliesTo(), componentRuleSettings.observeMode()));
        } catch (JacksonException exception) {
            return toolError("Invalid tool input: " + exception.getMessage());
        } catch (IllegalArgumentException | ConfigurationException exception) {
            return toolError(exception.getMessage());
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(jsonMapper, UpdateComponentRuleToolCallback.class, TOOL_NAME, exception);
        }
    }

    private static void applyInput(UpdateComponentRuleInput input, ComponentRule componentRule) {
        if (Boolean.TRUE.equals(input.allTools())) {
            if (StringUtils.isNotBlank(input.toolName())) {
                throw new IllegalArgumentException("Pass either toolName or allTools, not both");
            }

            componentRule.setToolName(null);
        } else if (StringUtils.isNotBlank(input.toolName())) {
            componentRule.setToolName(input.toolName());
        }

        RulePhase phase = input.phase() == null
            ? componentRule.getPhase() : ComponentRuleInputUtils.toPhase(input.phase());
        RuleAction ruleAction = input.ruleAction() == null
            ? componentRule.getRuleAction() : ComponentRuleInputUtils.toRuleAction(input.ruleAction());

        ComponentRuleInputUtils.checkPhaseSupportsRuleAction(phase, ruleAction);

        componentRule.setPhase(phase);
        componentRule.setRuleAction(ruleAction);

        if (ruleAction != RuleAction.REQUIRE_APPROVAL) {
            componentRule.setApprovalChannels(List.of());
        }

        if (input.condition() != null) {
            componentRule.setCondition(input.condition());
        }

        if (input.description() != null) {
            componentRule.setDescription(StringUtils.trimToNull(input.description()));
        }

        Boolean enabled = input.enabled();

        if (enabled != null) {
            componentRule.setEnabled(enabled);
        }

        Boolean strict = input.strict();

        if (strict != null) {
            componentRule.setStrict(strict);
        }
    }

    private static String toOtherLevelMessage(ComponentRule componentRule) {
        if (componentRule.getWorkspaceId() == null) {
            return "This rule applies to every workspace, so it can only be changed on Settings → AI → Agents → Agent Rules.";
        }

        return "This rule belongs to one workspace, so it can only be changed on that workspace's Agent Rules page.";
    }

    private String toolError(String message) {
        return ToolErrors.toolError(jsonMapper, message);
    }

    public record UpdateComponentRuleInput(
        @Nullable Long componentRuleId, @Nullable String toolName, @Nullable Boolean allTools, @Nullable String phase,
        @Nullable String ruleAction, @Nullable String condition, @Nullable String description,
        @Nullable Boolean enabled, @Nullable Boolean strict) {

        boolean isEmpty() {
            return StringUtils.isBlank(toolName) && !Boolean.TRUE.equals(allTools) && phase == null &&
                ruleAction == null && condition == null && description == null && enabled == null && strict == null;
        }
    }

    public record UpdateComponentRuleOutput(
        @Nullable Long componentRuleId, String appliesTo, boolean observeMode) {
    }
}
