/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.mcp.server.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO.NeededTable;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO.NeededWorkflow;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO.Place;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO.PreviewError;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO.State;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewSelectionDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceStateDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.ByteChefAppBuilderFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppPreviewReportFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppPreviewSelectionFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppSourceFacade;
import com.bytechef.ee.automation.app.mcp.server.tool.AppMcpTools.AppView;
import com.bytechef.ee.automation.app.mcp.server.tool.AppMcpTools.AppViewError;
import com.bytechef.ee.automation.app.mcp.server.tool.AppMcpTools.AppViewReport;
import com.bytechef.ee.automation.app.mcp.server.tool.AppMcpTools.AppViewSelection;
import com.bytechef.ee.automation.app.mcp.server.tool.AppMcpTools.AppViewState;
import com.bytechef.ee.automation.app.mcp.server.tool.AppMcpTools.AppViewUser;
import com.bytechef.ee.automation.app.mcp.server.tool.AppMcpTools.AppViewWorkflow;
import com.bytechef.ee.automation.app.mcp.server.tool.AppMcpTools.OpenedApp;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.security.domain.ApiKey;
import com.bytechef.platform.security.web.mcp.McpApiKeyEntity;
import com.bytechef.platform.user.dto.AdminUserDTO;
import com.bytechef.platform.user.facade.UserAccountFacade;
import com.bytechef.tenant.domain.TenantKey;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springaicommunity.mcp.security.server.apikey.authentication.ApiKeyAuthenticationToken;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppMcpToolsTest {

    private static final long APP_ID = 7;
    private static final long PREVIEW_INSTANCE_ID = 70;
    private static final String PREVIEW_ADDRESS =
        "https://bytechef.example.com/app-viewer.html?instance=70&mode=preview";
    private static final String SHA_256 = "a".repeat(64);
    private static final String SOURCE = "export default function App() { return null; }";
    private static final NeededTable TABLE = new NeededTable(
        "orders", "dt_orders", Map.of("customer", ColumnType.LINK, "owner", ColumnType.STRING),
        Set.of(AppDataTableOperation.READ), "owner", List.of("customer"), List.of("owner"),
        Map.of("customer", new LinkNeed("dt_customers", Map.of("name", ColumnType.STRING), "name")));

    private final ByteChefAppBuilderFacade byteChefAppBuilderFacade = mock(ByteChefAppBuilderFacade.class);
    private final ByteChefAppPreviewReportFacade byteChefAppPreviewReportFacade = mock(
        ByteChefAppPreviewReportFacade.class);
    private final ByteChefAppPreviewSelectionFacade byteChefAppPreviewSelectionFacade = mock(
        ByteChefAppPreviewSelectionFacade.class);
    private final ByteChefAppSourceFacade byteChefAppSourceFacade = mock(ByteChefAppSourceFacade.class);
    private final UserAccountFacade userAccountFacade = mock(UserAccountFacade.class);

    private final AppMcpTools appMcpTools = new AppMcpTools(
        byteChefAppBuilderFacade, byteChefAppPreviewReportFacade, byteChefAppPreviewSelectionFacade,
        byteChefAppSourceFacade, "https://bytechef.example.com/", userAccountFacade);

    @BeforeEach
    void beforeEach() {
        AdminUserDTO user = new AdminUserDTO();

        user.setFirstName("Ana");
        user.setId(5L);
        user.setLogin("ana@example.com");

        when(byteChefAppPreviewReportFacade.getLatestReport(APP_ID, SHA_256)).thenReturn(Optional.empty());
        when(byteChefAppSourceFacade.getRunnableDraft(PREVIEW_INSTANCE_ID)).thenReturn(
            new ByteChefAppSourceDTO(SOURCE, SHA_256, "Orders", Environment.DEVELOPMENT, null, null, 0, false));
        when(userAccountFacade.getAccount()).thenReturn(user);

        mockState(SHA_256);
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testOpenAppNamesTheAppAndItsPreviewAndTheSampleData() {
        OpenedApp openedApp = appMcpTools.openApp(APP_ID);

        assertThat(openedApp.appId()).isEqualTo(APP_ID);
        assertThat(openedApp.name()).isEqualTo("Orders");
        assertThat(openedApp.previewAddress()).isEqualTo(PREVIEW_ADDRESS);
        assertThat(openedApp.sampleData()).isTrue();
        assertThat(openedApp.note()).contains("sample data");
    }

    @Test
    void testOpenAppSaysThatThereIsNoSource() {
        mockState(null);

        assertThat(appMcpTools.openApp(APP_ID)
            .note()).contains("no accepted source yet");
    }

    @Test
    void testReadAppViewReturnsWhatTheViewNeeds() {
        AppView appView = appMcpTools.readAppView(APP_ID);

        assertThat(appView).isEqualTo(
            new AppView(
                APP_ID, "Orders", AppView.Status.READY, SHA_256, SOURCE, null, PREVIEW_ADDRESS,
                new AppViewUser(5, "ana@example.com", "Ana"), List.of(TABLE),
                List.of(new AppViewWorkflow("greet", "Greet", "{}"))));
    }

    @Test
    void testReadAppViewOfAnAppWithoutAnAcceptedSource() {
        mockState(null);

        AppView appView = appMcpTools.readAppView(APP_ID);

        assertThat(appView.status()).isEqualTo(AppView.Status.NO_SOURCE);
        assertThat(appView.source()).isNull();
        assertThat(appView.sourceSha256()).isNull();
        assertThat(appView.previewAddress()).isEqualTo(PREVIEW_ADDRESS);

        verifyNoInteractions(byteChefAppSourceFacade);
    }

    @Test
    void testReadAppViewOfASourceAboveTheLimitHasOnlyTheAddress() {
        when(byteChefAppSourceFacade.getRunnableDraft(PREVIEW_INSTANCE_ID)).thenThrow(
            new ConfigurationException("Too large", AppErrorType.SOURCE_TOO_LARGE));

        AppView appView = appMcpTools.readAppView(APP_ID);

        assertThat(appView.status()).isEqualTo(AppView.Status.SOURCE_TOO_LARGE);
        assertThat(appView.source()).isNull();
        assertThat(appView.previewAddress()).isEqualTo(PREVIEW_ADDRESS);
    }

    @Test
    void testReadAppViewKeepsOtherRefusals() {
        ConfigurationException exception = new ConfigurationException("Gone", AppErrorType.SOURCE_FILE_NOT_FOUND);

        when(byteChefAppSourceFacade.getRunnableDraft(PREVIEW_INSTANCE_ID)).thenThrow(exception);

        assertThatThrownBy(() -> appMcpTools.readAppView(APP_ID)).isSameAs(exception);
    }

    @ParameterizedTest
    @EnumSource
    void testReadAppViewSaysWhenTheViewShouldAskFirst(State state) {
        when(byteChefAppPreviewReportFacade.getLatestReport(APP_ID, SHA_256)).thenReturn(
            Optional.of(new ByteChefAppPreviewReportDTO(SHA_256, state, List.of())));

        AppView appView = appMcpTools.readAppView(APP_ID);

        assertThat(appView.lastReportState())
            .isEqualTo(state == State.ENDED || state == State.ASKING ? state : null);
    }

    @Test
    void testGetAppViewStateReturnsOnlyTheHash() {
        when(byteChefAppSourceFacade.getSourceState(PREVIEW_INSTANCE_ID)).thenReturn(
            new ByteChefAppSourceStateDTO(SHA_256));

        assertThat(appMcpTools.getAppViewState(APP_ID)).isEqualTo(new AppViewState(SHA_256));
    }

    @Test
    void testReportAppViewMarksTheReport() {
        AppViewReport report = new AppViewReport(
            SHA_256, State.FAILED, List.of(new AppViewError(Place.RENDER, "CODE", 3, 4, "broken")));

        assertThat(appMcpTools.reportAppView(APP_ID, report)).isEqualTo(report);

        verify(byteChefAppPreviewReportFacade).report(
            PREVIEW_INSTANCE_ID,
            new ByteChefAppPreviewReportDTO(
                SHA_256, State.FAILED, List.of(new PreviewError(Place.RENDER, "CODE", 3, 4, "broken")), true));
    }

    @Test
    void testSelectInAppViewReturnsTheStoredSelection() {
        when(byteChefAppPreviewSelectionFacade.select(anyLong(), any())).thenAnswer(
            invocation -> invocation.getArgument(1));

        AppViewSelection selection = new AppViewSelection(SHA_256, 3, List.of("Button"), List.of("Card"), null);

        assertThat(appMcpTools.selectInAppView(APP_ID, selection)).isEqualTo(selection);

        verify(byteChefAppPreviewSelectionFacade).select(
            PREVIEW_INSTANCE_ID,
            new ByteChefAppPreviewSelectionDTO(SHA_256, 3, List.of("Button"), List.of("Card"), null));
    }

    @Test
    void testAPersonWithoutTheRightIsRefusedInWords() {
        when(byteChefAppBuilderFacade.getState(APP_ID)).thenThrow(new AccessDeniedException("Access denied"));

        assertThatThrownBy(() -> appMcpTools.readAppView(APP_ID))
            .isInstanceOf(ExecutionException.class)
            .hasMessageContaining("not permitted");

        verifyNoInteractions(byteChefAppSourceFacade);
    }

    @ParameterizedTest
    @EnumSource
    void testAKeyOfAnotherEnvironmentIsRefused(Environment environment) {
        ApiKey apiKey = new ApiKey();

        apiKey.setEnvironment(environment);
        apiKey.setId(1L);
        apiKey.setSecretKey(String.valueOf(TenantKey.of()));
        apiKey.setType(PlatformType.AUTOMATION);

        McpApiKeyEntity mcpApiKeyEntity = new McpApiKeyEntity(apiKey, "ana@example.com", List.of());

        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(
            ApiKeyAuthenticationToken.authenticated(mcpApiKeyEntity.withWorkspaceId(1), List.of()));

        if (environment == Environment.DEVELOPMENT) {
            assertThat(appMcpTools.openApp(APP_ID)
                .name()).isEqualTo("Orders");

            return;
        }

        assertThatThrownBy(() -> appMcpTools.openApp(APP_ID))
            .isInstanceOf(ExecutionException.class)
            .hasMessageContaining("DEVELOPMENT only")
            .hasMessageContaining(environment.name());

        verifyNoInteractions(byteChefAppBuilderFacade);
    }

    private void mockState(@Nullable String acceptedSourceSha256) {
        ByteChefAppPlanDTO plan = new ByteChefAppPlanDTO("Orders", null, 1L, List.of(), List.of(), List.of());

        ByteChefAppBuilderStateDTO state = new ByteChefAppBuilderStateDTO(
            APP_ID, PREVIEW_INSTANCE_ID, 1, "Orders", plan, SHA_256, List.of(), List.of(TABLE),
            List.of(new NeededWorkflow("greet", "Greet", "{\"input\": true}", "{}")), List.of(), true, true,
            acceptedSourceSha256, false, false, true, false, false, List.of());

        when(byteChefAppBuilderFacade.getState(APP_ID)).thenReturn(state);
    }
}
