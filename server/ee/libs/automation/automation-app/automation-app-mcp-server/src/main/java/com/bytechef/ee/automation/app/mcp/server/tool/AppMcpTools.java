/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.mcp.server.tool;

import com.bytechef.ai.agent.tool.ToolFailures;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO.NeededTable;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO.NeededWorkflow;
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
import com.bytechef.ee.automation.app.mcp.server.exception.AppMcpErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.web.authentication.ApiKeyBoundPrincipal;
import com.bytechef.platform.user.dto.AdminUserDTO;
import com.bytechef.platform.user.facade.UserAccountFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.security.access.AccessDeniedException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class AppMcpTools {

    private static final String APP_ID_DESCRIPTION = "The id of the app, from listApps of the ByteChef MCP server";
    private static final Logger log = LoggerFactory.getLogger(AppMcpTools.class);
    private static final String NO_SOURCE_NOTE =
        "The app has no accepted source yet, so there is nothing to show. It appears in the view after the first save.";
    private static final String OPENED_NOTE =
        "The person sees the app in the view with sample data: nothing they do there is saved. If no view appeared, " +
            "give them previewAddress, where the app runs with the data of Development.";
    private static final String VIEWER_PATH = "/app-viewer.html?instance=%s&mode=preview";

    private final ByteChefAppBuilderFacade byteChefAppBuilderFacade;
    private final ByteChefAppPreviewReportFacade byteChefAppPreviewReportFacade;
    private final ByteChefAppPreviewSelectionFacade byteChefAppPreviewSelectionFacade;
    private final ByteChefAppSourceFacade byteChefAppSourceFacade;
    private final String publicUrl;
    private final UserAccountFacade userAccountFacade;

    @SuppressFBWarnings("EI")
    public AppMcpTools(
        ByteChefAppBuilderFacade byteChefAppBuilderFacade,
        ByteChefAppPreviewReportFacade byteChefAppPreviewReportFacade,
        ByteChefAppPreviewSelectionFacade byteChefAppPreviewSelectionFacade,
        ByteChefAppSourceFacade byteChefAppSourceFacade, @Nullable String publicUrl,
        UserAccountFacade userAccountFacade) {

        this.byteChefAppBuilderFacade = byteChefAppBuilderFacade;
        this.byteChefAppPreviewReportFacade = byteChefAppPreviewReportFacade;
        this.byteChefAppPreviewSelectionFacade = byteChefAppPreviewSelectionFacade;
        this.byteChefAppSourceFacade = byteChefAppSourceFacade;
        this.publicUrl = StringUtils.stripEnd(StringUtils.trimToEmpty(publicUrl), "/");
        this.userAccountFacade = userAccountFacade;
    }

    @Tool(
        description = "Show the person the current draft of an app run by ByteChef in a view in this chat, with sample "
            +
            "data. The view follows each later save by itself, so call it once for each app. Returns the name of the " +
            "app and the address of its preview. DEVELOPMENT only.")
    public OpenedApp openApp(@ToolParam(description = APP_ID_DESCRIPTION) long appId) {
        return call(
            "open the app", appId,
            state -> new OpenedApp(
                appId, state.name(), toPreviewAddress(state), true,
                state.acceptedSourceSha256() == null ? NO_SOURCE_NOTE : OPENED_NOTE));
    }

    @Tool(description = "For the view of openApp only: what the view needs to run the app with sample data.")
    public AppView readAppView(@ToolParam(description = APP_ID_DESCRIPTION) long appId) {
        return call("read the app", appId, this::toAppView);
    }

    @Tool(description = "For the view of openApp only: the hash of the current source.")
    public AppViewState getAppViewState(@ToolParam(description = APP_ID_DESCRIPTION) long appId) {
        return call(
            "read the state of the app", appId,
            state -> {
                ByteChefAppSourceStateDTO sourceState = byteChefAppSourceFacade.getSourceState(
                    state.previewInstanceId());

                return new AppViewState(sourceState.sha256());
            });
    }

    @Tool(description = "For the view of openApp only: stores how the app ran in the view.")
    public AppViewReport reportAppView(
        @ToolParam(description = APP_ID_DESCRIPTION) long appId,
        @ToolParam(description = "How the app ran") AppViewReport report) {

        return call(
            "store the report of the view", appId,
            state -> {
                byteChefAppPreviewReportFacade.report(
                    state.previewInstanceId(),
                    new ByteChefAppPreviewReportDTO(
                        report.sourceSha256(), report.state(), toPreviewErrors(report.errors()), true));

                return report;
            });
    }

    @Tool(description = "For the view of openApp only: stores the part of the app the person selected in the view.")
    public AppViewSelection selectInAppView(
        @ToolParam(description = APP_ID_DESCRIPTION) long appId,
        @ToolParam(description = "The selected part") AppViewSelection selection) {

        return call(
            "store the selection", appId,
            state -> toAppViewSelection(
                byteChefAppPreviewSelectionFacade.select(
                    state.previewInstanceId(),
                    new ByteChefAppPreviewSelectionDTO(
                        selection.sourceSha256(), selection.line(), selection.names(), selection.parents(),
                        selection.column()))));
    }

    private <T> T call(String operation, long appId, Function<ByteChefAppBuilderStateDTO, T> function) {
        checkEnvironment();

        try {
            return function.apply(byteChefAppBuilderFacade.getState(appId));
        } catch (AccessDeniedException exception) {
            throw ToolFailures.toExecutionException(
                log, operation, "Failed to " + operation, exception, AppMcpErrorType.NOT_PERMITTED);
        }
    }

    private static void checkEnvironment() {
        Optional<Environment> environment = ApiKeyBoundPrincipal.fetchCurrentEnvironment();

        if (environment.isPresent() && environment.get() != Environment.DEVELOPMENT) {
            throw new ExecutionException(
                "The draft of an app exists in DEVELOPMENT only, and this API key belongs to " + environment.get() +
                    ". Ask the person for a key of Development.",
                AppMcpErrorType.ENVIRONMENT_NOT_SUPPORTED);
        }
    }

    private @Nullable State fetchStateToAskAfter(long appId, String sourceSha256) {
        return byteChefAppPreviewReportFacade.getLatestReport(appId, sourceSha256)
            .map(ByteChefAppPreviewReportDTO::state)
            .filter(state -> state == State.ENDED || state == State.ASKING)
            .orElse(null);
    }

    private AppViewUser getCurrentUser() {
        AdminUserDTO user = userAccountFacade.getAccount();

        String name = Stream.of(user.getFirstName(), user.getLastName())
            .filter(StringUtils::isNotBlank)
            .collect(Collectors.joining(" "));

        return new AppViewUser(user.getId(), user.getLogin(), name.isEmpty() ? user.getLogin() : name);
    }

    private static boolean isSourceTooLarge(ConfigurationException exception) {
        return exception.getEntityClass() == App.class &&
            exception.getErrorKey() == AppErrorType.SOURCE_TOO_LARGE.getErrorKey();
    }

    private AppView toAppView(ByteChefAppBuilderStateDTO state) {
        String sourceSha256 = state.acceptedSourceSha256();

        if (sourceSha256 == null) {
            return toAppView(state, AppView.Status.NO_SOURCE, null, null);
        }

        try {
            ByteChefAppSourceDTO source = byteChefAppSourceFacade.getRunnableDraft(state.previewInstanceId());

            return toAppView(state, AppView.Status.READY, source.sha256(), source.source());
        } catch (ConfigurationException exception) {
            if (isSourceTooLarge(exception)) {
                return toAppView(state, AppView.Status.SOURCE_TOO_LARGE, sourceSha256, null);
            }

            throw exception;
        }
    }

    private AppView toAppView(
        ByteChefAppBuilderStateDTO state, AppView.Status status, @Nullable String sourceSha256,
        @Nullable String source) {

        List<AppViewWorkflow> workflows = state.workflows()
            .stream()
            .map(AppMcpTools::toAppViewWorkflow)
            .toList();

        return new AppView(
            state.appId(), state.name(), status, sourceSha256, source,
            sourceSha256 == null ? null : fetchStateToAskAfter(state.appId(), sourceSha256), toPreviewAddress(state),
            getCurrentUser(), state.tables(), workflows);
    }

    private static AppViewSelection toAppViewSelection(ByteChefAppPreviewSelectionDTO selection) {
        return new AppViewSelection(
            selection.sha256(), selection.line(), selection.names(), selection.parents(), selection.column());
    }

    private static AppViewWorkflow toAppViewWorkflow(NeededWorkflow workflow) {
        return new AppViewWorkflow(workflow.key(), workflow.name(), workflow.outputSchema());
    }

    private String toPreviewAddress(ByteChefAppBuilderStateDTO state) {
        return publicUrl + VIEWER_PATH.formatted(state.previewInstanceId());
    }

    private static List<PreviewError> toPreviewErrors(List<AppViewError> errors) {
        return errors.stream()
            .map(error -> new PreviewError(
                error.place(), error.code(), error.line(), error.column(), error.detail()))
            .toList();
    }

    @SuppressFBWarnings("EI")
    public record AppView(
        long appId, String name, Status status, @Nullable String sourceSha256, @Nullable String source,
        @Nullable State lastReportState, String previewAddress, AppViewUser user, List<NeededTable> tables,
        List<AppViewWorkflow> workflows) {

        public enum Status {
            NO_SOURCE, READY, SOURCE_TOO_LARGE
        }
    }

    public record AppViewError(
        Place place, @Nullable String code, @Nullable Integer line, @Nullable Integer column,
        @Nullable String detail) {
    }

    public record AppViewReport(String sourceSha256, State state, List<AppViewError> errors) {

        public AppViewReport {
            errors = List.copyOf(errors);
        }
    }

    public record AppViewSelection(
        String sourceSha256, int line, List<String> names, List<String> parents, @Nullable String column) {

        public AppViewSelection {
            names = List.copyOf(names);
            parents = List.copyOf(parents);
        }
    }

    public record AppViewState(@Nullable String sourceSha256) {
    }

    public record AppViewUser(long id, String login, String name) {
    }

    public record AppViewWorkflow(String key, @Nullable String name, @Nullable String outputSchema) {
    }

    public record OpenedApp(long appId, String name, String previewAddress, boolean sampleData, String note) {
    }
}
