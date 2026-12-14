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

import com.bytechef.ee.embedded.configuration.domain.Integration;
import com.bytechef.ee.embedded.configuration.tool.exception.IntegrationCodeWorkflowToolErrorType;
import com.bytechef.ee.platform.codeworkflow.configuration.domain.CodeWorkflowContainer.Language;
import com.bytechef.exception.ExecutionException;
import java.util.List;
import java.util.Optional;
import org.graalvm.polyglot.Context;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Timeout(120)
class IntegrationCodeWorkflowToolsIntTest extends AbstractEmbeddedConfigurationToolIntTest {

    private IntegrationCodeWorkflowTools integrationCodeWorkflowTools;

    @BeforeEach
    void beforeEach() {
        integrationCodeWorkflowTools = new IntegrationCodeWorkflowTools(integrationCodeWorkflowFacade);
    }

    @Test
    void testCreateIntegrationCodeWorkflowReturnsConfirmationMessage() {
        String result = integrationCodeWorkflowTools.createIntegrationCodeWorkflow("my-integration", "JAVASCRIPT");

        Integration integration = getCodeWorkflowIntegration();

        verify(integrationCodeWorkflowFacade).createEmptyCodeWorkflow("my-integration", Language.JAVASCRIPT);
        assertThat(integration.getComponentName()).isEqualTo("my-integration");
        assertThat(result).isEqualTo("Created code workflow integration " + integration.getId() + " (my-integration).");
    }

    @Test
    void testCreateIntegrationCodeWorkflowAcceptsLanguageNameCaseInsensitively() {
        assumePolyglotAvailable("python");

        integrationCodeWorkflowTools.createIntegrationCodeWorkflow("my-integration", "python");

        Integration integration = getCodeWorkflowIntegration();

        verify(integrationCodeWorkflowFacade).createEmptyCodeWorkflow("my-integration", Language.PYTHON);
        assertThat(integrationCodeWorkflowFacade.getCodeWorkflowLanguage(integration.getId()))
            .isEqualTo(Optional.of("PYTHON"));
    }

    @Test
    void testCreateIntegrationCodeWorkflowThrowsExecutionExceptionOnFacadeFailure() {
        assertThatThrownBy(
            () -> integrationCodeWorkflowTools.createIntegrationCodeWorkflow("my\"integration", "JAVASCRIPT"))
                .isInstanceOf(ExecutionException.class)
                .extracting(thrown -> ((ExecutionException) thrown).getErrorKey())
                .isEqualTo(IntegrationCodeWorkflowToolErrorType.CREATE.getErrorKey());

        assertThat(integrationCodeWorkflowFacade.getCodeWorkflowIntegrations()).isEmpty();
    }

    @Test
    void testCreateIntegrationCodeWorkflowRejectsJavaLanguage() {
        assertThatThrownBy(() -> integrationCodeWorkflowTools.createIntegrationCodeWorkflow("my-integration", "JAVA"))
            .isInstanceOf(ExecutionException.class)
            .extracting(thrown -> ((ExecutionException) thrown).getErrorKey())
            .isEqualTo(IntegrationCodeWorkflowToolErrorType.UNSUPPORTED_LANGUAGE.getErrorKey());

        assertThat(integrationCodeWorkflowFacade.getCodeWorkflowIntegrations()).isEmpty();
    }

    @Test
    void testCreateIntegrationCodeWorkflowRejectsUnknownLanguage() {
        assertThatThrownBy(() -> integrationCodeWorkflowTools.createIntegrationCodeWorkflow("my-integration", "COBOL"))
            .isInstanceOf(ExecutionException.class)
            .extracting(thrown -> ((ExecutionException) thrown).getErrorKey())
            .isEqualTo(IntegrationCodeWorkflowToolErrorType.UNSUPPORTED_LANGUAGE.getErrorKey());

        assertThat(integrationCodeWorkflowFacade.getCodeWorkflowIntegrations()).isEmpty();
    }

    @Test
    void testCreateIntegrationCodeWorkflowRejectsBlankLanguage() {
        assertThatThrownBy(() -> integrationCodeWorkflowTools.createIntegrationCodeWorkflow("my-integration", "   "))
            .isInstanceOf(ExecutionException.class)
            .extracting(thrown -> ((ExecutionException) thrown).getErrorKey())
            .isEqualTo(IntegrationCodeWorkflowToolErrorType.UNSUPPORTED_LANGUAGE.getErrorKey());

        assertThat(integrationCodeWorkflowFacade.getCodeWorkflowIntegrations()).isEmpty();
    }

    @Test
    void testUpdateIntegrationCodeWorkflowSourceReturnsConfirmationMessage() {
        long integrationId = createCodeWorkflowIntegration();

        String source = integrationCodeWorkflowFacade.getCodeWorkflowSource(integrationId);

        String updatedSource = source.replace(
            "A code workflow integration.", "An updated code workflow integration.");

        String result = integrationCodeWorkflowTools.updateIntegrationCodeWorkflowSource(integrationId, updatedSource);

        verify(integrationCodeWorkflowFacade).updateCodeWorkflowSource(integrationId, updatedSource);
        assertThat(result).isEqualTo("Updated code workflow integration " + integrationId + ".");
        assertThat(integrationCodeWorkflowFacade.getCodeWorkflowSource(integrationId)).isEqualTo(updatedSource);
    }

    @Test
    void testUpdateIntegrationCodeWorkflowSourceThrowsExecutionExceptionOnFacadeFailure() {
        long integrationId = createCodeWorkflowIntegration();

        String source = integrationCodeWorkflowFacade.getCodeWorkflowSource(integrationId);

        assertThatThrownBy(
            () -> integrationCodeWorkflowTools.updateIntegrationCodeWorkflowSource(integrationId, "content"))
                .isInstanceOf(ExecutionException.class)
                .extracting(thrown -> ((ExecutionException) thrown).getErrorKey())
                .isEqualTo(IntegrationCodeWorkflowToolErrorType.UPDATE_SOURCE.getErrorKey());

        assertThat(integrationCodeWorkflowFacade.getCodeWorkflowSource(integrationId)).isEqualTo(source);
    }

    private static void assumePolyglotAvailable(String languageId) {
        try (Context context = Context.create()) {
            context.eval(languageId, "1");
        } catch (RuntimeException exception) {
            Assumptions.assumeTrue(
                false, "Polyglot language '" + languageId + "' is not available: " + exception.getMessage());
        }
    }

    private long createCodeWorkflowIntegration() {
        Integration integration = integrationCodeWorkflowFacade.createEmptyCodeWorkflow(
            "my-integration", Language.JAVASCRIPT);

        return integration.getId();
    }

    private Integration getCodeWorkflowIntegration() {
        List<Integration> integrations = integrationCodeWorkflowFacade.getCodeWorkflowIntegrations();

        assertThat(integrations).hasSize(1);

        return integrations.getFirst();
    }
}
