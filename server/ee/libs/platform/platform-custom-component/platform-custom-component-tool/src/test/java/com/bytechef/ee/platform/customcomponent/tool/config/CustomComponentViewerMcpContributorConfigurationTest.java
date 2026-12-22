/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.customcomponent.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.mcp.server.spi.McpAppUiDescriptor;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ee.platform.customcomponent.configuration.facade.CustomComponentFacade;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.tool.ToolCallback;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class CustomComponentViewerMcpContributorConfigurationTest {

    private final CustomComponentViewerMcpContributorConfiguration configuration =
        new CustomComponentViewerMcpContributorConfiguration();

    @Test
    void testContributesCustomComponentToolsWithDescriptor() {
        McpServerToolCallbackContributor contributor = configuration.customComponentViewerMcpContributor(
            mock(CustomComponentFacade.class));

        List<String> toolNames = contributor.getToolCallbacks()
            .stream()
            .map(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .toList();

        assertThat(toolNames).containsExactlyInAnyOrder("getCustomComponentSource", "listCustomComponents");

        Map<String, McpAppUiDescriptor> descriptors = contributor.getMcpAppUiDescriptors();

        assertThat(descriptors.get("getCustomComponentSource")
            .resourceUri()).isEqualTo(CustomComponentViewerMcpContributorConfiguration.CUSTOM_COMPONENT_VIEWER_URI);
    }

    @Test
    void testRequiresAdminForTheToolsBackedByAdminOnlyFacadeMethods() {
        McpServerToolCallbackContributor contributor = configuration.customComponentViewerMcpContributor(
            mock(CustomComponentFacade.class));

        assertThat(contributor.isAdminRequired("getCustomComponentSource")).isTrue();
        assertThat(contributor.isAdminRequired("listCustomComponents")).isFalse();
    }

    @Test
    void testToolsArePlatformWide() {
        McpServerToolCallbackContributor contributor = configuration.customComponentViewerMcpContributor(
            mock(CustomComponentFacade.class));

        assertThat(contributor.isPlatformWide()).isTrue();
    }

    @Test
    void testShaperOmitsLanguageForViewerAutoDetection() {
        McpServerToolCallbackContributor contributor = configuration.customComponentViewerMcpContributor(
            mock(CustomComponentFacade.class));

        Map<String, Object> structuredContent = contributor.getMcpAppUiDescriptors()
            .get("getCustomComponentSource")
            .structuredContentShaper()
            .apply("const component = definition();");

        assertThat(structuredContent).containsEntry("source", "const component = definition();")
            .doesNotContainKey("language");
    }

    @Test
    void testShaperUnwrapsTheJsonEncodedSourceTheToolCallbackReturns() {
        String source = "({\n    name: \"leadEnricher\"\n})";

        CustomComponentFacade customComponentFacade = mock(CustomComponentFacade.class);

        when(customComponentFacade.getCustomComponentSource(1L)).thenReturn(source);

        McpServerToolCallbackContributor contributor = configuration.customComponentViewerMcpContributor(
            customComponentFacade);

        Map<String, McpAppUiDescriptor> descriptors = contributor.getMcpAppUiDescriptors();

        String customComponentResult = findToolCallback(contributor, "getCustomComponentSource").call("{\"id\":1}");

        assertThat(descriptors.get("getCustomComponentSource")
            .structuredContentShaper()
            .apply(customComponentResult)).containsEntry("source", source);
    }

    private static ToolCallback findToolCallback(McpServerToolCallbackContributor contributor, String toolName) {
        return contributor.getToolCallbacks()
            .stream()
            .filter(toolCallback -> toolName.equals(toolCallback.getToolDefinition()
                .name()))
            .findFirst()
            .orElseThrow();
    }
}
