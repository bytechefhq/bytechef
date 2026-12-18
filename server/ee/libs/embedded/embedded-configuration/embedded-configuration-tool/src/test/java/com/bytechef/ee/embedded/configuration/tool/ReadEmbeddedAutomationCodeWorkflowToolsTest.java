/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.embedded.configuration.dto.AutomationProjectDTO;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectCodeWorkflowFacade;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectFacade;
import com.bytechef.ee.embedded.configuration.tool.model.EmbeddedAutomationCodeWorkflowInfo;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ReadEmbeddedAutomationCodeWorkflowToolsTest {

    private final AutomationProjectCodeWorkflowFacade automationProjectCodeWorkflowFacade =
        mock(AutomationProjectCodeWorkflowFacade.class);
    private final AutomationProjectFacade automationProjectFacade = mock(AutomationProjectFacade.class);
    private final ReadEmbeddedAutomationCodeWorkflowTools tools = new ReadEmbeddedAutomationCodeWorkflowTools(
        automationProjectCodeWorkflowFacade, automationProjectFacade);

    @Test
    void testListEmbeddedAutomationCodeWorkflowsLeavesAnUnresolvedLanguageEmpty() {
        when(automationProjectFacade.getProjects())
            .thenReturn(List.of(automationProject(2L, "code", true)));
        when(automationProjectCodeWorkflowFacade.getCodeWorkflowState(2L))
            .thenReturn(Optional.empty());

        assertThat(tools.listEmbeddedAutomationCodeWorkflows())
            .containsExactly(new EmbeddedAutomationCodeWorkflowInfo(2L, "code", null));
    }

    private static AutomationProjectDTO automationProject(long id, String name, boolean codeWorkflowProject) {
        return new AutomationProjectDTO(
            id, name, null, null, List.of(), false, 1, null, List.of(), null, codeWorkflowProject, false, 0, null);
    }
}
