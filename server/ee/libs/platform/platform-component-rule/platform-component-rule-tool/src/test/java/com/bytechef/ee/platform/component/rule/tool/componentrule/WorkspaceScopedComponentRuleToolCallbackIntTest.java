/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.tool.componentrule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.automation.ai.tool.WorkspaceScopedFlatToolCallback;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class WorkspaceScopedComponentRuleToolCallbackIntTest extends AbstractComponentRuleToolIntTest {

    private WorkspaceScopedFlatToolCallback toolCallback;

    @BeforeEach
    void beforeEach() {
        Workspace workspace = new Workspace();

        workspace.setId(WORKSPACE_ID);

        WorkspaceFacade workspaceFacade = mock(WorkspaceFacade.class);

        when(workspaceFacade.getMyWorkspaces()).thenReturn(List.of(workspace));

        toolCallback = new WorkspaceScopedFlatToolCallback(
            new CreateComponentRuleToolCallback(componentRuleFacade), workspaceFacade);
    }

    @Test
    void testCallCreatesTheRuleInTheRequestedWorkspace() {
        String result = toolCallback.call(toInput(WORKSPACE_ID));

        assertThat(result).contains("componentRuleId");
        assertThat(componentRuleRepository.findAll())
            .singleElement()
            .extracting(ComponentRule::getWorkspaceId)
            .isEqualTo(WORKSPACE_ID);
    }

    @Test
    void testCallWritesNothingForAnInaccessibleWorkspace() {
        String result = toolCallback.call(toInput(OTHER_WORKSPACE_ID));

        assertThat(result).contains("not accessible");
        assertThat(componentRuleRepository.count()).isZero();
    }

    private static String toInput(long workspaceId) {
        return JsonUtils.write(
            Map.of(
                "componentName", "slack", "condition", "true", "environment", "DEVELOPMENT", "phase", "BEFORE",
                "ruleAction", "TAG", "toolName", "sendMessage", "workspaceId", workspaceId));
    }
}
