/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;

import com.bytechef.ee.embedded.configuration.domain.Integration;
import com.bytechef.ee.embedded.configuration.tool.exception.IntegrationCodeWorkflowToolErrorType;
import com.bytechef.ee.embedded.configuration.tool.model.IntegrationCodeWorkflowInfo;
import com.bytechef.ee.platform.codeworkflow.configuration.domain.CodeWorkflowContainer.Language;
import com.bytechef.exception.ExecutionException;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ReadIntegrationCodeWorkflowToolsIntTest extends AbstractEmbeddedConfigurationToolIntTest {

    private ReadIntegrationCodeWorkflowTools readIntegrationCodeWorkflowTools;

    @BeforeEach
    void beforeEach() {
        readIntegrationCodeWorkflowTools = new ReadIntegrationCodeWorkflowTools(integrationCodeWorkflowFacade);
    }

    @Test
    void testGetIntegrationCodeWorkflowSourceReturnsSourceText() {
        long integrationId = createCodeWorkflowIntegration();

        String result = readIntegrationCodeWorkflowTools.getIntegrationCodeWorkflowSource(integrationId);

        verify(integrationCodeWorkflowFacade).getCodeWorkflowSource(integrationId);
        assertThat(result).contains("componentName: \"my-integration\"")
            .contains("my_workflow");
    }

    @Test
    void testGetIntegrationCodeWorkflowSourceThrowsExecutionExceptionOnFacadeFailure() {
        long integrationId = createCodeWorkflowIntegration();

        ExecutionException executionException = withIntegrationCodeWorkflowTableRenamed(
            () -> readIntegrationCodeWorkflowTools.getIntegrationCodeWorkflowSource(integrationId));

        assertThat(executionException.getErrorKey())
            .isEqualTo(IntegrationCodeWorkflowToolErrorType.GET_SOURCE.getErrorKey());
        assertReportsTheExceptionType(executionException, "Failed to get code workflow source");
    }

    @Test
    void testListIntegrationCodeWorkflowsReturnsFacadeListWithResolvedLanguage() {
        long integrationId = createCodeWorkflowIntegration();

        List<IntegrationCodeWorkflowInfo> result = readIntegrationCodeWorkflowTools.listIntegrationCodeWorkflows();

        verify(integrationCodeWorkflowFacade).getCodeWorkflowIntegrations();
        assertThat(result).containsExactly(
            new IntegrationCodeWorkflowInfo(integrationId, "my-integration", "JAVASCRIPT"));
    }

    @Test
    void testListIntegrationCodeWorkflowsReturnsNullLanguageWhenInfoUnavailable() {
        long integrationId = createCodeWorkflowIntegration();

        doReturn(Optional.empty())
            .when(integrationCodeWorkflowFacade)
            .getCodeWorkflowLanguage(integrationId);

        List<IntegrationCodeWorkflowInfo> result = readIntegrationCodeWorkflowTools.listIntegrationCodeWorkflows();

        assertThat(result).containsExactly(new IntegrationCodeWorkflowInfo(integrationId, "my-integration", null));
    }

    @Test
    void testListIntegrationCodeWorkflowsThrowsExecutionExceptionOnFacadeFailure() {
        createCodeWorkflowIntegration();

        ExecutionException executionException =
            withIntegrationCodeWorkflowTableRenamed(readIntegrationCodeWorkflowTools::listIntegrationCodeWorkflows);

        assertThat(executionException.getErrorKey()).isEqualTo(IntegrationCodeWorkflowToolErrorType.LIST.getErrorKey());
        assertReportsTheExceptionType(executionException, "Failed to list code workflow integrations");
    }

    private long createCodeWorkflowIntegration() {
        Integration integration = integrationCodeWorkflowFacade.createEmptyCodeWorkflow(
            "my-integration", Language.JAVASCRIPT);

        return integration.getId();
    }
}
