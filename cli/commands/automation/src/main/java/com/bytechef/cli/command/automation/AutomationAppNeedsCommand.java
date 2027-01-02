/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.cli.command.automation;

import com.bytechef.cli.client.automationapp.ApiException;
import com.bytechef.cli.client.automationapp.model.AppCommitInputModel;
import com.bytechef.cli.client.automationapp.model.AppCommitModel;
import com.bytechef.cli.client.automationapp.model.AppConfirmedNeedModel;
import com.bytechef.cli.client.automationapp.model.AppConfirmedNeedsModel;
import com.bytechef.cli.client.automationapp.model.AppConnectionNeedModel;
import com.bytechef.cli.client.automationapp.model.AppDraftModel;
import com.bytechef.cli.client.automationapp.model.AppInstanceModel;
import com.bytechef.cli.client.automationapp.model.AppInstanceUserAuthUpdateModel;
import com.bytechef.cli.client.automationapp.model.AppNeedChoicesModel;
import com.bytechef.cli.client.automationapp.model.AppNeedsConfirmationModel;
import com.bytechef.cli.client.automationapp.model.AppNeedsModel;
import com.bytechef.cli.client.automationapp.model.AppNeedsUpdateModel;
import com.bytechef.cli.client.automationapp.model.AppPreviewChoicesUpdateModel;
import com.bytechef.cli.client.automationapp.model.AppPreviewModel;
import com.bytechef.cli.client.automationapp.model.AppUserAuthModeModel;
import com.bytechef.cli.core.config.CliConfig;
import com.bytechef.cli.core.error.CliException;
import com.bytechef.cli.core.output.OutputRenderer;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.shell.core.command.CommandContext;
import org.springframework.shell.core.command.CommandOption;
import org.springframework.shell.core.command.annotation.Command;
import org.springframework.shell.core.command.annotation.Option;

/**
 * @author Ivica Cardic
 */
@org.springframework.stereotype.Component
public class AutomationAppNeedsCommand {

    private Path configPath = Path.of(System.getProperty("user.home"), ".bytechef", "config");
    private Map<String, String> environmentVariables = System.getenv();
    private Path workingDirectory = Path.of("")
        .toAbsolutePath();
    private InputStream in = System.in;
    private PrintStream err = System.err;
    private PrintStream out = System.out;

    @Command(
        name = "automation app needs set",
        description = "Replace the needs of the app's draft, in DEVELOPMENT, from a needs file and --connection "
            + "options. The needs stay unaccepted unless --accept is passed, which needs APP_MANAGE.")
    public void needsSet(
        CommandContext commandContext,
        @Option(
            longName = "file",
            description = "A JSON file with the needs: workflows, tables, connections, apiCollections and "
                + "agents, each keyed by its key. A file without agents keeps the app's agents, an empty agents object "
                + "removes them. - reads standard input.") String file,
        @Option(
            longName = "connection",
            description = "Connection needs as key=component:version, comma separated or repeated.") String connection,
        @Option(longName = "accept", defaultValue = "false") boolean accept,
        @Option(longName = "app-id") Long appId,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment,
        @Option(longName = "output", defaultValue = "json") String output) {

        needsSet(
            file, joinValues(commandContext, "connection"), accept, appId, profile, host, token, environment,
            output);
    }

    void needsSet(
        String file, String connection, boolean accept, Long appId, String profile, String host, String token,
        String environment, String output) {

        if (file == null && connection == null) {
            throw new CliException(1, "Pass --file with the needs, --connection, or both.");
        }

        CliConfig config = AppCommandSupport.resolveDevelopment(
            configPath, environmentVariables, profile, host, token, environment, null);
        long resolvedAppId = AppCommandSupport.locateApp(workingDirectory, appId, config)
            .appId();
        AppNeedsModel appNeedsModel = file == null ? new AppNeedsModel() : readNeeds(config, file);

        for (Map.Entry<String, String> entry : parsePairs("--connection", connection).entrySet()) {
            appNeedsModel.putConnectionsItem(entry.getKey(), toConnectionNeed(entry.getKey(), entry.getValue()));
        }

        AppNeedsUpdateModel appNeedsUpdateModel = new AppNeedsUpdateModel();

        appNeedsUpdateModel.setNeeds(appNeedsModel);
        appNeedsUpdateModel.setAccept(accept);

        AppDraftModel appDraftModel;

        try {
            appDraftModel = AutomationClientFactory.appDraftApi(config)
                .updateAppNeeds(resolvedAppId, appNeedsUpdateModel, null);
        } catch (ApiException exception) {
            throw AutomationClientFactory.toCliException(exception, config.environment(),
                AppCommandSupport.MANAGE_PERMISSION);
        }

        DraftSummary draftSummary = toDraftSummary(AppCommandSupport.required(appDraftModel, "the draft"));

        new OutputRenderer(out).render(draftSummary, output);

        List<String> keptAgents = draftSummary.keptAgents();

        if (file != null && !keptAgents.isEmpty()) {
            err.println(
                "Notice: the file does not mention agents. The app keeps: " + String.join(", ", keptAgents) + ".");
        }
    }

    @Command(
        name = "automation app needs list",
        description = "Show the needs of the app's draft, whether they are accepted, and the draft's commit.")
    public void needsList(
        @Option(longName = "app-id") Long appId,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment,
        @Option(longName = "output", defaultValue = "json") String output) {

        CliConfig config = AppCommandSupport.resolveDevelopment(
            configPath, environmentVariables, profile, host, token, environment, null);
        long resolvedAppId = AppCommandSupport.locateApp(workingDirectory, appId, config)
            .appId();
        AppDraftModel appDraftModel;

        try {
            appDraftModel = AutomationClientFactory.appDraftApi(config)
                .getAppDraft(resolvedAppId, null);
        } catch (ApiException exception) {
            throw AutomationClientFactory.toCliException(exception, config.environment(),
                AppCommandSupport.MANAGE_PERMISSION);
        }

        new OutputRenderer(out).render(toDraftSummary(AppCommandSupport.required(appDraftModel, "the draft")), output);
    }

    @Command(
        name = "automation app commit set",
        description = "Set the git commit of the app's draft, in DEVELOPMENT. The next publish of the project takes it.")
    public void commitSet(
        @Option(longName = "sha", required = true, description = "The full git commit sha.") String sha,
        @Option(longName = "ref", description = "The git branch or tag the commit is on.") String ref,
        @Option(longName = "app-id") Long appId,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment,
        @Option(longName = "output", defaultValue = "json") String output) {

        CliConfig config = AppCommandSupport.resolveDevelopment(
            configPath, environmentVariables, profile, host, token, environment, null);
        long resolvedAppId = AppCommandSupport.locateApp(workingDirectory, appId, config)
            .appId();

        AppCommitModel appCommitModel = setCommit(config, resolvedAppId, ref, sha);

        new OutputRenderer(out).render(appCommitModel, output);

        warnWithoutRef(err, resolvedAppId, appCommitModel);
    }

    @Command(
        name = "automation app preview set",
        description = "Choose the tables, connections, API collections and the deployments of workflows and agents "
            + "the app's preview uses, and its sign-in, in DEVELOPMENT. Only accepted needs can be filled. Choices "
            + "not passed stay as they are.")
    public void previewSet(
        CommandContext commandContext,
        @Option(
            longName = "table", description = "Tables as key=dataTableId, comma separated or repeated.") String table,
        @Option(
            longName = "deployment",
            description = "Workflows of other projects as key=projectDeploymentId, comma separated or repeated.") String deployment,
        @Option(
            longName = "connection",
            description = "Connections as key=connectionId, comma separated or repeated.") String connection,
        @Option(
            longName = "api-collection",
            description = "API collections as key=apiCollectionId, comma separated or repeated.") String apiCollection,
        @Option(
            longName = "agent-deployment",
            description = "Agents of other projects as key=projectDeploymentId, comma separated or repeated.") String agentDeployment,
        @Option(
            longName = "workflow-deployment",
            description = "The project deployment whose workflows the preview calls.") Long workflowDeployment,
        @Option(longName = "sign-in", description = "NONE, OPTIONAL or REQUIRED.") String signIn,
        @Option(longName = "app-id") Long appId,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment,
        @Option(longName = "output", defaultValue = "json") String output) {

        previewSet(
            joinValues(commandContext, "table"), joinValues(commandContext, "deployment"),
            joinValues(commandContext, "connection"), joinValues(commandContext, "api-collection"),
            joinValues(commandContext, "agent-deployment"), workflowDeployment, signIn, appId, profile, host, token,
            environment, output);
    }

    void previewSet(
        String table, String deployment, String connection, String apiCollection, String agentDeployment,
        Long workflowDeployment, String signIn, Long appId, String profile, String host, String token,
        String environment, String output) {

        CliConfig config = AppCommandSupport.resolveDevelopment(
            configPath, environmentVariables, profile, host, token, environment, null);
        long resolvedAppId = AppCommandSupport.locateApp(workingDirectory, appId, config)
            .appId();
        boolean choicesGiven = table != null || deployment != null || connection != null || apiCollection != null
            || agentDeployment != null || workflowDeployment != null;

        if (!choicesGiven && signIn == null) {
            throw new CliException(
                1, "Pass at least one of --table, --deployment, --connection, --api-collection, "
                    + "--agent-deployment, --workflow-deployment and --sign-in.");
        }

        AppNeedChoicesModel requestedChoices = new AppNeedChoicesModel();

        addChoices(requestedChoices, table, deployment, connection, apiCollection, agentDeployment);

        AppUserAuthModeModel userAuthMode = signIn == null ? null : parseSignIn(signIn);
        AppPreviewModel appPreviewModel = null;
        boolean choicesSaved = false;

        try {
            if (choicesGiven) {
                AppPreviewChoicesUpdateModel appPreviewChoicesUpdateModel = new AppPreviewChoicesUpdateModel();

                appPreviewChoicesUpdateModel.setChoices(requestedChoices);
                appPreviewChoicesUpdateModel.setWorkflowProjectDeploymentId(
                    workflowDeployment == null
                        ? getWorkflowProjectDeploymentId(config, resolvedAppId) : workflowDeployment);

                appPreviewModel = AutomationClientFactory.appPreviewApi(config)
                    .setAppPreviewChoices(resolvedAppId, appPreviewChoicesUpdateModel, null);
                choicesSaved = true;
            }

            if (userAuthMode != null) {
                AppInstanceUserAuthUpdateModel appInstanceUserAuthUpdateModel = new AppInstanceUserAuthUpdateModel();

                appInstanceUserAuthUpdateModel.setUserAuthMode(userAuthMode);

                appPreviewModel = AutomationClientFactory.appPreviewApi(config)
                    .updateAppPreviewUserAuth(resolvedAppId, appInstanceUserAuthUpdateModel, null);
            }
        } catch (ApiException exception) {
            CliException cliException = AutomationClientFactory.toCliException(
                exception, config.environment(), AppCommandSupport.MANAGE_PERMISSION);

            if (choicesSaved) {
                throw AppCommandSupport.withNote(
                    cliException,
                    " The choices were saved, the sign-in was not. Run the command again with only --sign-in " + signIn
                        + ".");
            }

            throw cliException;
        }

        new OutputRenderer(out).render(
            toPreviewSummary(AppCommandSupport.required(appPreviewModel, "the preview")), output);
    }

    @Command(
        name = "automation app confirm",
        description = "Confirm the needs of the app in a project deployment for a project version, filling each need "
            + "with what --table, --deployment, --connection, --api-collection and --agent-deployment choose.")
    public void confirm(
        CommandContext commandContext,
        @Option(longName = "project-deployment", required = true) Long projectDeploymentId,
        @Option(longName = "version", required = true, description = "The project version.") Integer version,
        @Option(
            longName = "table", description = "Tables as key=dataTableId, comma separated or repeated.") String table,
        @Option(
            longName = "deployment",
            description = "Workflows of other projects as key=projectDeploymentId, comma separated or repeated.") String deployment,
        @Option(
            longName = "connection",
            description = "Connections as key=connectionId, comma separated or repeated.") String connection,
        @Option(
            longName = "api-collection",
            description = "API collections as key=apiCollectionId, comma separated or repeated.") String apiCollection,
        @Option(
            longName = "agent-deployment",
            description = "Agents of other projects as key=projectDeploymentId, comma separated or repeated.") String agentDeployment,
        @Option(longName = "app-id") Long appId,
        @Option(longName = "profile") String profile,
        @Option(longName = "host") String host,
        @Option(longName = "token") String token,
        @Option(longName = "environment") String environment,
        @Option(longName = "output", defaultValue = "json") String output) {

        confirm(
            projectDeploymentId, version, joinValues(commandContext, "table"),
            joinValues(commandContext, "deployment"), joinValues(commandContext, "connection"),
            joinValues(commandContext, "api-collection"), joinValues(commandContext, "agent-deployment"), appId,
            profile, host, token, environment, output);
    }

    void confirm(
        Long projectDeploymentId, Integer version, String table, String deployment, String connection,
        String apiCollection, String agentDeployment, Long appId, String profile, String host, String token,
        String environment,
        String output) {

        CliConfig config = AppCommandSupport.resolve(
            configPath, environmentVariables, profile, host, token, environment, null);
        AppCommandSupport.AppLocation appLocation = AppCommandSupport.locateApp(workingDirectory, appId, config);
        long instanceId = AppCommandSupport.resolveDeployedInstanceId(
            appLocation, projectDeploymentId, null, config);
        AppNeedChoicesModel appNeedChoicesModel = new AppNeedChoicesModel();

        addChoices(appNeedChoicesModel, table, deployment, connection, apiCollection, agentDeployment);

        AppNeedsConfirmationModel appNeedsConfirmationModel = new AppNeedsConfirmationModel();

        appNeedsConfirmationModel.setProjectVersion(version);
        appNeedsConfirmationModel.setChoices(appNeedChoicesModel);

        AppConfirmedNeedsModel appConfirmedNeedsModel;

        try {
            appConfirmedNeedsModel = AutomationClientFactory.appNeedApi(config)
                .confirmAppNeeds(instanceId, appNeedsConfirmationModel, null);
        } catch (ApiException exception) {
            throw AutomationClientFactory.toCliException(exception, config.environment(),
                AppCommandSupport.MANAGE_PERMISSION);
        }

        new OutputRenderer(out).render(
            toConfirmedNeedSummaries(AppCommandSupport.required(appConfirmedNeedsModel, "the confirmed needs")),
            output);

        warnAboutTables(config, instanceId, AppTableStatuses.getTableRows(appConfirmedNeedsModel));
    }

    void setConfigPath(Path configPath) {
        this.configPath = configPath;
    }

    void setEnvironmentVariables(Map<String, String> environmentVariables) {
        this.environmentVariables = environmentVariables;
    }

    void setWorkingDirectory(Path workingDirectory) {
        this.workingDirectory = workingDirectory;
    }

    void setInput(InputStream in) {
        this.in = in;
    }

    void setOutput(PrintStream out, PrintStream err) {
        this.out = out;
        this.err = err;
    }

    static AppCommitModel setCommit(CliConfig config, long appId, String ref, String sha) {
        AppCommitInputModel appCommitInputModel = new AppCommitInputModel();

        appCommitInputModel.setGitRef(ref);
        appCommitInputModel.setGitCommitSha(sha);

        try {
            return AppCommandSupport.required(
                AutomationClientFactory.appDraftApi(config)
                    .setAppCommit(appId, appCommitInputModel, null),
                "the commit of app " + appId);
        } catch (ApiException exception) {
            throw AutomationClientFactory.toCliException(
                exception, config.environment(), AutomationAppReleaseCommand.DEPLOY_PERMISSION);
        }
    }

    static void warnWithoutRef(PrintStream err, long appId, AppCommitModel appCommitModel) {
        String gitRef = appCommitModel.getGitRef();

        if (gitRef == null || gitRef.isBlank()) {
            err.println(
                "Notice: app " + appId + " has no git ref. A release on Vercel cannot start without one: set it with "
                    + "'bytechef automation app commit set --app-id " + appId + " --sha "
                    + appCommitModel.getGitCommitSha() + " --ref <branch or tag>'.");
        }
    }

    private void warnAboutTables(CliConfig config, long instanceId, List<AppConfirmedNeedModel> tableRows) {
        if (tableRows.isEmpty()) {
            return;
        }

        AppInstanceModel appInstanceModel;

        try {
            appInstanceModel = AppCommandSupport.required(
                AutomationClientFactory.appInstanceApi(config)
                    .getAppInstance(instanceId, null),
                "app instance " + instanceId);
        } catch (ApiException exception) {
            err.println(
                "Notice: the needs were confirmed, but who reaches the tables could not be checked: the app could not "
                    + "be read (HTTP " + exception.getCode() + ").");

            return;
        }

        for (AppConfirmedNeedModel tableRow : tableRows) {
            String usedByLiveVersion =
                Boolean.TRUE.equals(tableRow.getUsedByLiveVersion()) ? ", used by the live version" : "";
            List<String> warnings = AppTableWarnings.describe(
                AppTableStatuses.getDescribedNeeds(config, tableRow), appInstanceModel.getHostingTarget(),
                appInstanceModel.getUserAuthMode());

            for (String warning : warnings) {
                err.println(
                    "Warning: table '" + tableRow.getKey() + "' (data table " + tableRow.getFillingId()
                        + usedByLiveVersion + "): " + warning);
            }
        }
    }

    private AppNeedsModel readNeeds(CliConfig config, String file) {
        Map<String, Object> needs = JsonFiles.read("--file", file, in, new TypeReference<>() {});
        ObjectMapper clientObjectMapper = AutomationClientFactory.appApiClient(config)
            .getObjectMapper();

        ObjectMapper objectMapper = clientObjectMapper.copy();

        objectMapper.enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);

        try {
            return objectMapper.convertValue(needs, AppNeedsModel.class);
        } catch (IllegalArgumentException exception) {
            if (exception.getCause() instanceof UnrecognizedPropertyException unrecognizedPropertyException) {
                throw new CliException(
                    1, "Invalid --file: the key '" + unrecognizedPropertyException.getPropertyName()
                        + "' is not known. Use " + String.join(
                            ", ",
                            unrecognizedPropertyException.getKnownPropertyIds()
                                .stream()
                                .map(String::valueOf)
                                .sorted()
                                .toList())
                        + ".");
            }

            throw new CliException(1, "Invalid --file: " + exception.getMessage());
        }
    }

    private static void addChoices(
        AppNeedChoicesModel appNeedChoicesModel, String table, String deployment, String connection,
        String apiCollection, String agentDeployment) {

        parseIds("--table", table).forEach(appNeedChoicesModel::putTablesItem);
        parseIds("--deployment", deployment).forEach(appNeedChoicesModel::putProjectDeploymentsItem);
        parseIds("--connection", connection).forEach(appNeedChoicesModel::putConnectionsItem);
        parseIds("--api-collection", apiCollection).forEach(appNeedChoicesModel::putApiCollectionsItem);
        parseIds("--agent-deployment", agentDeployment).forEach(
            appNeedChoicesModel::putAgentProjectDeploymentIdsItem);
    }

    private static Long getWorkflowProjectDeploymentId(CliConfig config, long appId) throws ApiException {
        AppPreviewModel appPreviewModel = AppCommandSupport.required(
            AutomationClientFactory.appPreviewApi(config)
                .getAppPreview(appId, null),
            "the preview of app " + appId);

        return appPreviewModel.getWorkflowProjectDeploymentId();
    }

    private static String joinValues(CommandContext commandContext, String longName) {
        return commandContext.parsedInput()
            .options()
            .stream()
            .filter(commandOption -> longName.equals(commandOption.longName()))
            .map(CommandOption::value)
            .filter(value -> value != null && !value.isBlank())
            .collect(Collectors.collectingAndThen(
                Collectors.joining(","), values -> values.isEmpty() ? null : values));
    }

    private static Map<String, Long> parseIds(String optionName, String value) {
        Map<String, Long> ids = new LinkedHashMap<>();

        for (Map.Entry<String, String> entry : parsePairs(optionName, value).entrySet()) {
            try {
                ids.put(entry.getKey(), Long.parseLong(entry.getValue()));
            } catch (NumberFormatException exception) {
                throw new CliException(
                    1, "Invalid " + optionName + ": '" + entry.getValue() + "' of '" + entry.getKey()
                        + "' is not an id.");
            }
        }

        return ids;
    }

    private static Map<String, String> parsePairs(String optionName, String value) {
        Map<String, String> pairs = new LinkedHashMap<>();

        if (value == null || value.isBlank()) {
            return pairs;
        }

        for (String pair : value.split(",")) {
            int separatorIndex = pair.indexOf('=');

            if (separatorIndex <= 0 || separatorIndex == pair.length() - 1) {
                throw new CliException(1, "Invalid " + optionName + ": '" + pair + "' is not key=value.");
            }

            String key = pair.substring(0, separatorIndex)
                .trim();

            if (pairs.put(key, pair.substring(separatorIndex + 1)
                .trim()) != null) {

                throw new CliException(1, "Invalid " + optionName + ": the key '" + key + "' is listed twice.");
            }
        }

        return pairs;
    }

    private static AppUserAuthModeModel parseSignIn(String signIn) {
        try {
            return AppUserAuthModeModel.fromValue(signIn.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new CliException(1, "Unknown --sign-in '" + signIn + "'. Use NONE, OPTIONAL or REQUIRED.");
        }
    }

    private static AppConnectionNeedModel toConnectionNeed(String key, String value) {
        int separatorIndex = value.lastIndexOf(':');

        if (separatorIndex <= 0) {
            throw new CliException(
                1, "Invalid --connection: '" + key + "=" + value + "' is not key=component:version.");
        }

        AppConnectionNeedModel appConnectionNeedModel = new AppConnectionNeedModel();

        appConnectionNeedModel.setComponentName(value.substring(0, separatorIndex));

        try {
            appConnectionNeedModel.setConnectionVersion(Integer.parseInt(value.substring(separatorIndex + 1)));
        } catch (NumberFormatException exception) {
            throw new CliException(
                1, "Invalid --connection: the version of '" + key + "' is not a number.");
        }

        return appConnectionNeedModel;
    }

    private static List<ConfirmedNeedSummary> toConfirmedNeedSummaries(
        AppConfirmedNeedsModel appConfirmedNeedsModel) {

        List<AppConfirmedNeedModel> needs = appConfirmedNeedsModel.getNeeds();

        return needs == null ? List.of()
            : needs.stream()
                .map(need -> new ConfirmedNeedSummary(
                    AppCommandSupport.valueOf(need.getKind()), need.getKey(), need.getFillingId(),
                    need.getUsedByLiveVersion()))
                .toList();
    }

    private static DraftSummary toDraftSummary(AppDraftModel appDraftModel) {
        return new DraftSummary(
            appDraftModel.getAppId(), AppCommandSupport.valueOf(appDraftModel.getKind()),
            appDraftModel.getNeedsAccepted(), appDraftModel.getAccepted(), appDraftModel.getGitRef(),
            appDraftModel.getGitCommitSha(), appDraftModel.getNeeds(),
            AppCommandSupport.nullToEmpty(appDraftModel.getKeptAgents()));
    }

    private static PreviewSummary toPreviewSummary(AppPreviewModel appPreviewModel) {
        AppConfirmedNeedsModel choices = appPreviewModel.getChoices();

        AppInstanceModel appInstanceModel = appPreviewModel.getAppInstance();

        return new PreviewSummary(
            appInstanceModel == null ? null : appInstanceModel.getId(),
            appPreviewModel.getWorkflowProjectDeploymentId(),
            choices == null ? List.of() : toConfirmedNeedSummaries(choices),
            AppCommandSupport.nullToEmpty(appPreviewModel.getMissingNeeds()));
    }

    public record ConfirmedNeedSummary(String kind, String key, Long fillingId, Boolean usedByLiveVersion) {
    }

    @SuppressFBWarnings(
        value = {
            "EI_EXPOSE_REP", "EI_EXPOSE_REP2"
        }, justification = "Rendered once as the command's output.")
    public record DraftSummary(
        Long appId, String kind, Boolean needsAccepted, Boolean accepted, String gitRef, String gitCommitSha,
        AppNeedsModel needs, List<String> keptAgents) {
    }

    public record PreviewSummary(
        Long instanceId, Long workflowProjectDeploymentId, List<ConfirmedNeedSummary> choices,
        List<String> missingNeeds) {

        public PreviewSummary {
            choices = List.copyOf(choices);
            missingNeeds = List.copyOf(missingNeeds);
        }
    }
}
