/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.mcp.server.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.mcp.server.domain.ManagementMcpToolArea;
import com.bytechef.ai.mcp.server.domain.ManagementMcpToolSettings;
import com.bytechef.ai.mcp.server.service.ManagementMcpToolService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.config.ApplicationProperties.Automation;
import com.bytechef.ee.automation.app.facade.ByteChefAppBuilderFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppPreviewReportFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppPreviewSelectionFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppSourceFacade;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.domain.ApiKey;
import com.bytechef.platform.security.web.mcp.McpApiKeyEntity;
import com.bytechef.platform.user.facade.UserAccountFacade;
import com.bytechef.tenant.domain.TenantKey;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springaicommunity.mcp.security.server.apikey.authentication.ApiKeyAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AppMcpServerConfigurationTest {

    private static final Authentication PERSON = UsernamePasswordAuthenticationToken.authenticated(
        "ana@example.com", null, List.of());

    private final ApplicationProperties applicationProperties = new ApplicationProperties();
    private final ManagementMcpToolService managementMcpToolService = mock(ManagementMcpToolService.class);

    private AppMcpServerConfiguration appMcpServerConfiguration;

    @BeforeEach
    void beforeEach() {
        when(managementMcpToolService.getSettings()).thenReturn(ManagementMcpToolSettings.empty());
        when(managementMcpToolService.isEnabled(any(), any())).thenReturn(true);

        appMcpServerConfiguration = new AppMcpServerConfiguration(
            applicationProperties, mock(ByteChefAppBuilderFacade.class), mock(ByteChefAppPreviewReportFacade.class),
            mock(ByteChefAppPreviewSelectionFacade.class), mock(ByteChefAppSourceFacade.class),
            managementMcpToolService, mock(UserAccountFacade.class));
    }

    @Test
    void testExactlyFiveToolsAreServed() {
        assertThat(getToolNames(PERSON)).containsExactly(
            "getAppViewState", "openApp", "readAppView", "reportAppView", "selectInAppView");
    }

    @Test
    void testOnlyOpenAppIsForTheModelAndHasTheView() {
        Map<String, McpSchema.Tool> tools = getTools();

        assertThat(tools).allSatisfy((name, tool) -> {
            Map<String, Object> uiMeta = name.equals("openApp")
                ? Map.of("resourceUri", "ui://bytechef/app-viewer", "visibility", List.of("model", "app"))
                : Map.of("visibility", List.of("app"));

            assertThat(tool.meta()).isEqualTo(Map.of("ui", uiMeta));
            assertThat(tool.title()).isNotBlank();
        });
    }

    @Test
    void testTheHintsSayWhichToolsStoreSomething() {
        Map<String, McpSchema.Tool> tools = getTools();

        assertThat(tools).allSatisfy((name, tool) -> {
            McpSchema.ToolAnnotations toolAnnotations = tool.annotations();

            assertThat(toolAnnotations.destructiveHint()).isFalse();
            assertThat(toolAnnotations.readOnlyHint())
                .isEqualTo(!name.equals("reportAppView") && !name.equals("selectInAppView"));
        });
    }

    @Test
    void testEveryToolTakesAnAppIdAndNeitherAWorkspaceNorAnEnvironment() {
        Map<String, McpSchema.Tool> tools = getTools();

        assertThat(tools.values()).allSatisfy(tool -> assertThat(String.valueOf(tool.inputSchema()))
            .contains("appId")
            .doesNotContain("workspaceId", "environment"));
    }

    @Test
    void testASwitchedOffAreaClosesTheTools() {
        ManagementMcpToolSettings settings = ManagementMcpToolSettings.empty();

        when(
            managementMcpToolService.isEnabled(
                argThat(tool -> tool != null && tool.area() == ManagementMcpToolArea.BYTECHEF_APPS), eq(settings)))
                    .thenReturn(false);

        assertThat(getToolNames(PERSON)).isEmpty();
    }

    @Test
    void testSwitchedOffAutomationClosesTheTools() {
        Automation automation = applicationProperties.getAutomation();

        automation.setEnabled(false);

        assertThat(getToolNames(PERSON)).isEmpty();
    }

    @Test
    void testAKeyOfEmbeddedAndNobodyGetNoTools() {
        assertThat(getToolNames(newApiKeyAuthentication(PlatformType.EMBEDDED))).isEmpty();
        assertThat(getToolNames(newApiKeyAuthentication(PlatformType.AUTOMATION))).hasSize(5);
        assertThat(appMcpServerConfiguration.getToolSpecifications(null)).isEmpty();
    }

    @Test
    void testAServerIsBuiltForEachPath() {
        assertThat(appMcpServerConfiguration.appMcpAsyncServer()).isNotNull();
        assertThat(appMcpServerConfiguration.canonicalAppMcpAsyncServer()).isNotNull();
    }

    @Test
    void testThePageMayStartItsWorkersFromABlob() {
        List<McpServerFeatures.AsyncResourceSpecification> resourceSpecifications =
            AppMcpServerConfiguration.getResourceSpecifications();

        assertThat(resourceSpecifications).hasSize(1);

        McpServerFeatures.AsyncResourceSpecification resourceSpecification = resourceSpecifications.getFirst();

        McpSchema.Resource resource = resourceSpecification.resource();

        assertThat(resource.uri()).isEqualTo("ui://bytechef/app-viewer");
        assertThat(resource.meta())
            .isEqualTo(Map.of("ui", Map.of("csp", Map.of("resourceDomains", List.of("blob:")))));
    }

    private List<String> getToolNames(Authentication authentication) {
        return appMcpServerConfiguration.getToolSpecifications(authentication)
            .stream()
            .map(McpServerFeatures.AsyncToolSpecification::tool)
            .map(McpSchema.Tool::name)
            .toList();
    }

    private Map<String, McpSchema.Tool> getTools() {
        return appMcpServerConfiguration.getToolSpecifications(PERSON)
            .stream()
            .map(McpServerFeatures.AsyncToolSpecification::tool)
            .collect(Collectors.toMap(McpSchema.Tool::name, tool -> tool));
    }

    private static Authentication newApiKeyAuthentication(PlatformType type) {
        ApiKey apiKey = new ApiKey();

        apiKey.setEnvironment(Environment.DEVELOPMENT);
        apiKey.setId(1L);
        apiKey.setSecretKey(String.valueOf(TenantKey.of()));
        apiKey.setType(type);

        return ApiKeyAuthenticationToken.authenticated(
            new McpApiKeyEntity(apiKey, "ana@example.com", List.of()), List.of());
    }
}
