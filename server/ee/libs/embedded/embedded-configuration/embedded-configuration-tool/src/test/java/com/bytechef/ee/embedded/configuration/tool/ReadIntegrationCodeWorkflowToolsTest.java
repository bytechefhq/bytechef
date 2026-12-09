/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.bytechef.ee.embedded.configuration.domain.Integration;
import com.bytechef.ee.embedded.configuration.facade.IntegrationCodeWorkflowFacade;
import com.bytechef.ee.embedded.configuration.tool.model.IntegrationCodeWorkflowInfo;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(MockitoExtension.class)
class ReadIntegrationCodeWorkflowToolsTest {

    @Mock
    private IntegrationCodeWorkflowFacade integrationCodeWorkflowFacade;

    @Test
    void testListIntegrationCodeWorkflowsReturnsNullLanguageWhenInfoUnavailable() {
        ReadIntegrationCodeWorkflowTools tools = new ReadIntegrationCodeWorkflowTools(integrationCodeWorkflowFacade);

        Integration integration = new Integration();

        integration.setId(1L);
        integration.setComponentName("my-integration");

        when(integrationCodeWorkflowFacade.getCodeWorkflowIntegrations()).thenReturn(List.of(integration));
        when(integrationCodeWorkflowFacade.getCodeWorkflowLanguage(1L)).thenReturn(Optional.empty());

        List<IntegrationCodeWorkflowInfo> result = tools.listIntegrationCodeWorkflows();

        assertThat(result).containsExactly(
            new IntegrationCodeWorkflowInfo(1L, "my-integration", null));
    }
}
