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

import com.bytechef.ee.embedded.configuration.dto.AutomationProjectCodeWorkflowSourceDTO;
import com.bytechef.ee.embedded.configuration.dto.AutomationProjectDTO;
import com.bytechef.ee.embedded.configuration.tool.exception.EmbeddedAutomationCodeWorkflowToolErrorType;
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
class EmbeddedAutomationCodeWorkflowToolsIntTest extends AbstractEmbeddedConfigurationToolIntTest {

    private EmbeddedAutomationCodeWorkflowTools embeddedAutomationCodeWorkflowTools;

    @BeforeEach
    void beforeEach() {
        embeddedAutomationCodeWorkflowTools = new EmbeddedAutomationCodeWorkflowTools(
            automationProjectCodeWorkflowFacade);
    }

    @Test
    void testCreateEmbeddedAutomationCodeWorkflowReturnsTheNewAutomationId() {
        String result = embeddedAutomationCodeWorkflowTools.createEmbeddedAutomationCodeWorkflow(
            "invoice-sync", "javascript", "  Syncs invoices  ");

        AutomationProjectDTO automationProject = getCodeWorkflowAutomation();

        verify(automationProjectCodeWorkflowFacade).createEmptyCodeWorkflow(
            "invoice-sync", Language.JAVASCRIPT, "Syncs invoices", null, List.of(), null);
        assertThat(automationProject.name()).isEqualTo("invoice-sync");
        assertThat(automationProject.description()).isEqualTo("Syncs invoices");
        assertThat(result)
            .isEqualTo("Created Embedded automation code workflow " + automationProject.id() + " (invoice-sync).");
    }

    @Test
    void testCreateEmbeddedAutomationCodeWorkflowPassesNoBlankDescription() {
        embeddedAutomationCodeWorkflowTools.createEmbeddedAutomationCodeWorkflow("invoice-sync", "JAVASCRIPT", " ");

        AutomationProjectDTO automationProject = getCodeWorkflowAutomation();

        verify(automationProjectCodeWorkflowFacade).createEmptyCodeWorkflow(
            "invoice-sync", Language.JAVASCRIPT, null, null, List.of(), null);
        assertThat(automationProject.description()).isEqualTo("A code workflow.");
    }

    @Test
    void testCreateEmbeddedAutomationCodeWorkflowThrowsExecutionExceptionOnFacadeFailure() {
        createCodeWorkflowAutomation();

        assertThatThrownBy(
            () -> embeddedAutomationCodeWorkflowTools.createEmbeddedAutomationCodeWorkflow(
                "invoice-sync", "JAVASCRIPT", null))
                    .isInstanceOf(ExecutionException.class)
                    .hasMessageStartingWith("Failed to create Embedded automation code workflow")
                    .extracting(thrown -> ((ExecutionException) thrown).getErrorKey())
                    .isEqualTo(EmbeddedAutomationCodeWorkflowToolErrorType.CREATE.getErrorKey());

        assertThat(automationProjectFacade.getProjects()).hasSize(1);
    }

    @Test
    void testUpdateEmbeddedAutomationCodeWorkflowSourceSavesTheSource() {
        long automationProjectId = createCodeWorkflowAutomation();

        String updatedSource = getSource(automationProjectId).replace(
            "A code workflow.", "An updated code workflow.");

        String result = embeddedAutomationCodeWorkflowTools.updateEmbeddedAutomationCodeWorkflowSource(
            automationProjectId, updatedSource);

        verify(automationProjectCodeWorkflowFacade).updateCodeWorkflowSource(automationProjectId, updatedSource);
        assertThat(result).isEqualTo("Updated Embedded automation code workflow " + automationProjectId + ".");
        assertThat(getSource(automationProjectId)).isEqualTo(updatedSource);
    }

    @Test
    void testUpdateEmbeddedAutomationCodeWorkflowSourceThrowsExecutionExceptionOnCompileFailure() {
        long automationProjectId = createCodeWorkflowAutomation();

        String source = getSource(automationProjectId);

        assertThatThrownBy(
            () -> embeddedAutomationCodeWorkflowTools.updateEmbeddedAutomationCodeWorkflowSource(
                automationProjectId, "broken"))
                    .isInstanceOf(ExecutionException.class)
                    .hasMessageStartingWith("Failed to update Embedded automation code workflow source")
                    .extracting(thrown -> ((ExecutionException) thrown).getErrorKey())
                    .isEqualTo(EmbeddedAutomationCodeWorkflowToolErrorType.UPDATE_SOURCE.getErrorKey());

        assertThat(getSource(automationProjectId)).isEqualTo(source);
    }

    private long createCodeWorkflowAutomation() {
        return automationProjectCodeWorkflowFacade.createEmptyCodeWorkflow(
            "invoice-sync", Language.JAVASCRIPT, null, null, List.of(), null);
    }

    private AutomationProjectDTO getCodeWorkflowAutomation() {
        List<AutomationProjectDTO> automationProjects = automationProjectFacade.getProjects();

        assertThat(automationProjects).hasSize(1);

        AutomationProjectDTO automationProject = automationProjects.getFirst();

        assertThat(automationProject.codeWorkflowProject()).isTrue();

        return automationProject;
    }

    private String getSource(long automationProjectId) {
        AutomationProjectCodeWorkflowSourceDTO codeWorkflowSource =
            automationProjectCodeWorkflowFacade.getCodeWorkflowSource(automationProjectId);

        return codeWorkflowSource.content();
    }
}
