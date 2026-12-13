/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;

import com.bytechef.ee.embedded.configuration.tool.exception.EmbeddedAutomationCodeWorkflowToolErrorType;
import com.bytechef.ee.embedded.configuration.tool.model.EmbeddedAutomationCodeWorkflowInfo;
import com.bytechef.ee.platform.codeworkflow.configuration.domain.CodeWorkflowContainer.Language;
import com.bytechef.exception.ExecutionException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ReadEmbeddedAutomationCodeWorkflowToolsIntTest extends AbstractEmbeddedConfigurationToolIntTest {

    private ReadEmbeddedAutomationCodeWorkflowTools readEmbeddedAutomationCodeWorkflowTools;

    @BeforeEach
    void beforeEach() {
        readEmbeddedAutomationCodeWorkflowTools = new ReadEmbeddedAutomationCodeWorkflowTools(
            automationProjectCodeWorkflowFacade, automationProjectFacade);
    }

    @Test
    void testGetEmbeddedAutomationCodeWorkflowSourceReturnsTheSource() {
        long automationProjectId = createCodeWorkflowAutomation("code");

        String result = readEmbeddedAutomationCodeWorkflowTools.getEmbeddedAutomationCodeWorkflowSource(
            automationProjectId);

        verify(automationProjectCodeWorkflowFacade).getCodeWorkflowSource(automationProjectId);
        assertThat(result).contains("name: \"code\"")
            .contains("my_workflow");
    }

    @Test
    void testGetEmbeddedAutomationCodeWorkflowSourceThrowsExecutionExceptionOnFacadeFailure() {
        long automationProjectId = automationProjectFacade.createProject("visual", null, null, null, null);

        assertThatThrownBy(
            () -> readEmbeddedAutomationCodeWorkflowTools.getEmbeddedAutomationCodeWorkflowSource(
                automationProjectId))
                    .isInstanceOf(ExecutionException.class)
                    .hasMessageStartingWith("Failed to get Embedded automation code workflow source")
                    .extracting(thrown -> ((ExecutionException) thrown).getErrorKey())
                    .isEqualTo(EmbeddedAutomationCodeWorkflowToolErrorType.GET_SOURCE.getErrorKey());
    }

    @Test
    void testListEmbeddedAutomationCodeWorkflowsListsOnlyCodeWorkflowAutomations() {
        automationProjectFacade.createProject("visual", null, null, null, null);

        long automationProjectId = createCodeWorkflowAutomation("code");

        List<EmbeddedAutomationCodeWorkflowInfo> result =
            readEmbeddedAutomationCodeWorkflowTools.listEmbeddedAutomationCodeWorkflows();

        assertThat(automationProjectFacade.getProjects()).hasSize(2);
        assertThat(result).containsExactly(
            new EmbeddedAutomationCodeWorkflowInfo(automationProjectId, "code", "JAVASCRIPT"));
    }

    private long createCodeWorkflowAutomation(String name) {
        return automationProjectCodeWorkflowFacade.createEmptyCodeWorkflow(
            name, Language.JAVASCRIPT, null, null, List.of(), null);
    }
}
