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
public class CreateComponentRuleToolCallback implements ToolCallback {

    static final String TOOL_NAME = "createComponentRule";

    private static final String DESCRIPTION =
        """
            Create a component rule. Call proposeComponentRuleCondition first and confirm the condition with the admin
            before calling this — this tool writes to the database. An AFTER-phase rule must use TAG; BLOCK and
            REQUIRE_APPROVAL are rejected, because the tool has already run by then. Returns the new rule's id,
            appliesTo and observeMode; when observeMode is true, tell the admin that a BLOCK or REQUIRE_APPROVAL rule only
            records the call for now and that Rule Settings on the Agent Rules page turn that off. Where the chat was opened decides what the rule governs, and no input changes it: the
            organization's Agent Rules page creates rules for EVERY_WORKSPACE, every other place creates rules for
            THIS_WORKSPACE only.""";

    private static final String INPUT_SCHEMA =
        """
            {
                "type": "object",
                "properties": {
                    "componentName": {"type": "string", "description": "The component the rule governs"},
                    "toolName": {"type": "string", "description": "Optional — omit to govern every tool of the component"},
                    "phase": {"type": "string", "description": "BEFORE or AFTER"},
                    "ruleAction": {"type": "string", "description": "BLOCK, TAG or REQUIRE_APPROVAL. AFTER rules must be TAG."},
                    "condition": {"type": "string", "description": "The formula body, validated by proposeComponentRuleCondition first"},
                    "description": {"type": "string", "description": "What the rule is for, in plain English. An approval request shows it as the reason, or the condition when it is empty."},
                    "strict": {"type": "boolean", "description": "Fail closed in the rule dialog: fire when the condition cannot be evaluated. Default false."}
                },
                "required": ["componentName", "phase", "ruleAction", "condition"]
            }""";

    private final ComponentRuleFacade componentRuleFacade;
    private final JsonMapper jsonMapper = new JsonMapper();

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public CreateComponentRuleToolCallback(ComponentRuleFacade componentRuleFacade) {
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
            CreateComponentRuleInput input = jsonMapper.readValue(toolInput, CreateComponentRuleInput.class);

            if (StringUtils.isBlank(input.componentName())) {
                return toolError("componentName is required");
            }

            if (StringUtils.isBlank(input.condition())) {
                return toolError("condition is required");
            }

            RulePhase phase = ComponentRuleInputUtils.toPhase(input.phase());
            RuleAction ruleAction = ComponentRuleInputUtils.toRuleAction(input.ruleAction());

            ComponentRuleInputUtils.checkPhaseSupportsRuleAction(phase, ruleAction);

            ComponentRuleScope componentRuleScope = ComponentRuleScope.fetchScope(toolContext);

            if (componentRuleScope == null) {
                return toolError(ComponentRuleScope.UNAVAILABLE_MESSAGE);
            }

            ComponentRule componentRule = new ComponentRule();

            componentRule.setComponentName(input.componentName());
            componentRule.setToolName(input.toolName());
            componentRule.setWorkspaceId(componentRuleScope.workspaceId());
            componentRule.setPhase(phase);
            componentRule.setRuleAction(ruleAction);
            componentRule.setCondition(input.condition());
            componentRule.setDescription(input.description());
            componentRule.setStrict(Boolean.TRUE.equals(input.strict()));

            ComponentRuleSettings componentRuleSettings = componentRuleFacade.getSettings(
                componentRuleScope.workspaceId());

            ComponentRule savedComponentRule = componentRuleFacade.saveComponentRule(componentRule);

            return jsonMapper.writeValueAsString(
                new CreateComponentRuleOutput(
                    savedComponentRule.getId(), componentRuleScope.appliesTo(), componentRuleSettings.observeMode()));
        } catch (JacksonException exception) {
            return toolError("Invalid tool input: " + exception.getMessage());
        } catch (IllegalArgumentException | ConfigurationException exception) {
            return toolError(exception.getMessage());
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(jsonMapper, CreateComponentRuleToolCallback.class, TOOL_NAME, exception);
        }
    }

    private String toolError(String message) {
        return ToolErrors.toolError(jsonMapper, message);
    }

    public record CreateComponentRuleInput(
        String componentName, @Nullable String toolName, String phase, String ruleAction, String condition,
        @Nullable String description, @Nullable Boolean strict) {
    }

    public record CreateComponentRuleOutput(
        @Nullable Long componentRuleId, String appliesTo, boolean observeMode) {
    }
}
