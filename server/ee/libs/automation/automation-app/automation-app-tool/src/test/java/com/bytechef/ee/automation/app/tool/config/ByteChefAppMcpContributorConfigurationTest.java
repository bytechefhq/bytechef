/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.mcp.server.domain.ManagementMcpToolArea;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.facade.AppDraftFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppBuilderFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppPreviewReportFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppPreviewSelectionFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppSourceFacade;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.io.ClassPathResource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ByteChefAppMcpContributorConfigurationTest {

    private final ByteChefAppMcpContributorConfiguration configuration = new ByteChefAppMcpContributorConfiguration(
        new ClassPathResource("bytechef_app_guide.md"));

    @Test
    void testContributesTheToolsWithTheWorkspace() {
        McpServerToolCallbackContributor contributor = newContributor(mock(ByteChefAppSourceFacade.class));

        assertThat(contributor.getToolArea()).isEqualTo(ManagementMcpToolArea.BYTECHEF_APPS);
        assertThat(contributor.getToolCallbacks())
            .hasSize(9)
            .allSatisfy(toolCallback -> assertThat(toolCallback.getToolDefinition()
                .inputSchema()).contains("workspaceId", "environment"));
    }

    @Test
    void testContributesNothingWithoutTheAppModule() {
        assertThat(newContributor(null).getToolCallbacks()).isEmpty();
    }

    @Test
    void testInstructionsNeedTheSaveTool() {
        McpServerToolCallbackContributor contributor = newContributor(mock(ByteChefAppSourceFacade.class));

        assertThat(contributor.getInstructions(Set.of("listApps"))).isEmpty();

        List<String> instructions = contributor.getInstructions(Set.of("listApps", "saveAppSource"));

        assertThat(instructions).singleElement()
            .asString()
            .contains("DEVELOPMENT", "getAppPreviewErrors", "getAppSelection", "undoAppSource")
            .hasSizeLessThan(1000);
    }

    private McpServerToolCallbackContributor newContributor(
        @Nullable ByteChefAppSourceFacade byteChefAppSourceFacade) {

        return configuration.byteChefAppMcpContributor(
            newProvider(mock(AppDraftFacade.class)), new ApplicationProperties(),
            newProvider(mock(ByteChefAppBuilderFacade.class)), newProvider(mock(ByteChefAppPreviewReportFacade.class)),
            newProvider(mock(ByteChefAppPreviewSelectionFacade.class)),
            newProvider(byteChefAppSourceFacade), mock(WorkspaceFacade.class));
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> newProvider(@Nullable T bean) {
        ObjectProvider<T> objectProvider = mock(ObjectProvider.class);

        when(objectProvider.getIfAvailable()).thenReturn(bean);

        return objectProvider;
    }
}
