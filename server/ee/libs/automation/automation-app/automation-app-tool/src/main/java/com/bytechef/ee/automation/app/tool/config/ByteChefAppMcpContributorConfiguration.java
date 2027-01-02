/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.tool.config;

import com.bytechef.ai.mcp.server.domain.ManagementMcpToolArea;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ai.tool.util.ToolInstructionsUtils;
import com.bytechef.automation.ai.tool.WorkspaceScopedFlatToolCallback;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.facade.AppDraftFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppBuilderFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppPreviewReportFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppPreviewSelectionFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppSourceFacade;
import com.bytechef.ee.automation.app.tool.ByteChefAppMcpTools;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnEEVersion
@ConditionalOnProperty(name = "bytechef.ai.mcp.server.enabled", havingValue = "true", matchIfMissing = true)
public class ByteChefAppMcpContributorConfiguration {

    private static final String INSTRUCTIONS = ToolInstructionsUtils.read("instructions_bytechef_app_mcp.txt");
    private static final String SAVE_TOOL_NAME = "saveAppSource";

    private final String guide;

    @SuppressFBWarnings("CT_CONSTRUCTOR_THROW")
    public ByteChefAppMcpContributorConfiguration(
        @Value("classpath:bytechef_app_guide.md") Resource guideResource) {

        this.guide = read(guideResource);
    }

    @Bean
    McpServerToolCallbackContributor byteChefAppMcpContributor(
        ObjectProvider<AppDraftFacade> appDraftFacadeProvider, ApplicationProperties applicationProperties,
        ObjectProvider<ByteChefAppBuilderFacade> byteChefAppBuilderFacadeProvider,
        ObjectProvider<ByteChefAppPreviewReportFacade> byteChefAppPreviewReportFacadeProvider,
        ObjectProvider<ByteChefAppPreviewSelectionFacade> byteChefAppPreviewSelectionFacadeProvider,
        ObjectProvider<ByteChefAppSourceFacade> byteChefAppSourceFacadeProvider, WorkspaceFacade workspaceFacade) {

        return new McpServerToolCallbackContributor() {

            @Override
            public List<String> getInstructions(Set<String> toolNames) {
                return toolNames.contains(SAVE_TOOL_NAME) ? List.of(INSTRUCTIONS) : List.of();
            }

            @Override
            public ManagementMcpToolArea getToolArea() {
                return ManagementMcpToolArea.BYTECHEF_APPS;
            }

            @Override
            public List<ToolCallback> getToolCallbacks() {
                AppDraftFacade appDraftFacade = appDraftFacadeProvider.getIfAvailable();
                ByteChefAppBuilderFacade byteChefAppBuilderFacade = byteChefAppBuilderFacadeProvider.getIfAvailable();
                ByteChefAppPreviewReportFacade byteChefAppPreviewReportFacade =
                    byteChefAppPreviewReportFacadeProvider.getIfAvailable();
                ByteChefAppPreviewSelectionFacade byteChefAppPreviewSelectionFacade =
                    byteChefAppPreviewSelectionFacadeProvider.getIfAvailable();
                ByteChefAppSourceFacade byteChefAppSourceFacade = byteChefAppSourceFacadeProvider.getIfAvailable();

                if (appDraftFacade == null || byteChefAppBuilderFacade == null ||
                    byteChefAppPreviewReportFacade == null || byteChefAppPreviewSelectionFacade == null ||
                    byteChefAppSourceFacade == null) {

                    return List.of();
                }

                ByteChefAppMcpTools byteChefAppMcpTools = new ByteChefAppMcpTools(
                    appDraftFacade, byteChefAppBuilderFacade, byteChefAppPreviewReportFacade,
                    byteChefAppPreviewSelectionFacade, byteChefAppSourceFacade, guide,
                    applicationProperties.getPublicUrl());

                List<ToolCallback> toolCallbacks = new ArrayList<>();

                for (ToolCallback toolCallback : ToolCallbacks.from(byteChefAppMcpTools)) {
                    toolCallbacks.add(new WorkspaceScopedFlatToolCallback(toolCallback, workspaceFacade));
                }

                return toolCallbacks;
            }
        };
    }

    private static String read(Resource resource) {
        try {
            return resource.getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new UncheckedIOException("Failed to read " + resource.getDescription(), exception);
        }
    }
}
