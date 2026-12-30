/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.tool;

import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Approval;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Kind;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Source;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.State;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO.NeededAgent;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO.NeededTable;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO.NeededWorkflow;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedWorkflow;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDiffDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppDataTableBindingRules;
import com.bytechef.ee.automation.app.facade.AppDraftFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppBuilderFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppSourceFacade;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.tool.ByteChefAppUiSourceTools.AppContextWorkflow.Status;
import com.bytechef.ee.automation.app.util.AppHashes;
import com.bytechef.exception.AbstractException;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.fasterxml.jackson.annotation.JsonInclude;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class ByteChefAppUiSourceTools {

    static final String TOOL_CONTEXT_APP_ID_KEY = "bytechef.agentTool.byteChefAppId";
    static final String TOOL_CONTEXT_RUN_KEY = "bytechef.agentTool.byteChefAppUiRun";

    private static final Logger log = LoggerFactory.getLogger(ByteChefAppUiSourceTools.class);

    private static final String READ_AGAIN_HINT =
        "Call getAppContext again, make the change in the source it returns and save with its sourceSha256";
    private static final String SOURCE_KEEPS_CHANGING_HINT =
        "Don't call getAppContext or saveAppSource again. Say in your answer that somebody else keeps changing the " +
            "source and that the change was not saved";
    private static final String SOURCE_FILE_GONE_HINT = "Don't save again. Say that in your answer";
    private static final String STOP_HINT = "Don't save again. Say in your answer that a person has to accept it first";

    private final AppDraftFacade appDraftFacade;
    private final ByteChefAppBuilderFacade byteChefAppBuilderFacade;
    private final ByteChefAppSourceFacade byteChefAppSourceFacade;

    @SuppressFBWarnings("EI")
    public ByteChefAppUiSourceTools(
        AppDraftFacade appDraftFacade, ByteChefAppBuilderFacade byteChefAppBuilderFacade,
        ByteChefAppSourceFacade byteChefAppSourceFacade) {

        this.appDraftFacade = appDraftFacade;
        this.byteChefAppBuilderFacade = byteChefAppBuilderFacade;
        this.byteChefAppSourceFacade = byteChefAppSourceFacade;
    }

    @Tool(
        description = "Get everything about the app whose screen you write: its planned screens, its tables with the " +
            "columns the app may read and write, the linked columns it may show (links) and the parts of " +
            "useTable it may use (operations; useSummary needs rows, the operation READ), its workflows " +
            "with their input and output schemas, the current source and its hash (sourceSha256). A workflow with " +
            "the status PLANNED is not built and deployed yet, and one with the status UNAVAILABLE can't be found " +
            "now: neither can be called. While workflowsDeployed is false, a new workflow of the app is not deployed " +
            "yet and calls to it fail, or Development still runs an older version of it. workflowsDeployed is null " +
            "for an app without new workflows: then only the status of each workflow counts. " +
            "agents are the agents a Chat of the app may use. READY: write the Chat with its key. NOT_DEPLOYED: " +
            "write it too, and say in your answer that the chat works in the preview after the project is deployed. " +
            "NOT_CONFIRMED: the agent is in another project and nobody has confirmed it for this app. Write the Chat " +
            "only if the person wants it, and say that somebody who manages the app has to confirm the agent. " +
            "UNAVAILABLE: the agent can't be found or read now. Write the Chat only if the person wants it, and say " +
            "that it may not work. With mayPause the agent can need an approval or ask a question, and its answer is " +
            "stopped there. remembers says if it knows the earlier messages of the chat. " +
            "A new app has no source: currentSource and sourceSha256 are null.")
    public AppContext getAppContext(ToolContext toolContext) {
        long appId = getAppId(toolContext);
        ByteChefAppUiRun run = getRun(toolContext);

        run.recordContextRead();

        try {
            ByteChefAppSourceDiffDTO sourceDiff = byteChefAppSourceFacade.getDraftDiff(appId);

            ByteChefAppToolChecks.checkSourceWritable(appDraftFacade.getDraft(appId), sourceDiff);

            ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.getState(appId);

            ByteChefAppPlanDTO plan = state.plan();

            return new AppContext(
                state.name(), plan.description(), plan.screens(), getTables(state), getWorkflows(state),
                getAgents(state), state.workflowsDeployed(),
                sourceDiff == null ? null : sourceDiff.currentSource(),
                sourceDiff == null ? null : sourceDiff.currentSha256());
        } catch (RuntimeException exception) {
            throw ByteChefAppToolChecks.toFailure(log, "read the app", exception);
        }
    }

    @Tool(
        description = "Save the whole source file of the app. It replaces the current source. Returns the hash of " +
            "the saved source (sourceSha256), which the next save expects.")
    public SavedAppSource saveAppSource(
        @ToolParam(description = "The complete content of App.tsx, never a part of it") @Nullable String source,
        @ToolParam(
            description = "The sourceSha256 of the source you changed, from getAppContext or from your last save. " +
                "Leave it out when getAppContext returned null",
            required = false) @Nullable String expectedSha256,
        ToolContext toolContext) {

        long appId = getAppId(toolContext);
        ByteChefAppUiRun run = getRun(toolContext);

        if (source == null || source.isBlank()) {
            AbstractException refusal = ByteChefAppToolChecks.newRefusal(
                "source is required and must be the complete content of App.tsx. Nothing was saved");

            run.recordSaveFailure(refusal.getMessage());

            throw refusal;
        }

        try {
            String sourceSha256 = byteChefAppSourceFacade.saveSource(
                appId, source, expectedSha256 == null || expectedSha256.isBlank() ? null : expectedSha256);

            run.recordSave(sourceSha256);

            return new SavedAppSource(sourceSha256);
        } catch (RuntimeException exception) {
            if (!(exception instanceof AbstractException)) {
                run.recordUnconfirmedSave(AppHashes.toSha256(source.getBytes(StandardCharsets.UTF_8)));
            }

            AbstractException failure = ByteChefAppToolChecks.toFailure(log, "save the source", exception);

            run.recordSaveFailure(failure.getMessage());

            throw toSaveFailure(failure, run);
        }
    }

    private static List<AppContextAgent> getAgents(ByteChefAppBuilderStateDTO state) {
        List<AppContextAgent> agents = new ArrayList<>();

        for (NeededAgent neededAgent : state.neededAgents()) {
            AppAgentAbilitiesDTO abilities = neededAgent.abilities();

            String label = abilities.state() == State.HIDDEN ? null : abilities.label();

            agents.add(
                new AppContextAgent(
                    neededAgent.key(), label, getAgentStatus(abilities), abilities.chatMemory(),
                    mayPause(abilities)));
        }

        return agents;
    }

    private static AppContextAgentStatus getAgentStatus(AppAgentAbilitiesDTO abilities) {
        Source source = abilities.source();

        if (abilities.state() != State.AVAILABLE || source == null) {
            return AppContextAgentStatus.UNAVAILABLE;
        }

        return switch (source) {
            case DEPLOYED -> AppContextAgentStatus.READY;
            case DRAFT -> AppContextAgentStatus.NOT_DEPLOYED;
            case PUBLISHED -> AppContextAgentStatus.NOT_CONFIRMED;
        };
    }

    private static long getAppId(ToolContext toolContext) {
        Map<String, Object> context = toolContext.getContext();

        if (context.get(TOOL_CONTEXT_APP_ID_KEY) instanceof Number appId) {
            return appId.longValue();
        }

        throw ByteChefAppToolChecks.newRefusal("No app was chosen for this run");
    }

    private static List<AppContextLink> getLinks(Map<String, LinkNeed> links, Set<String> writableColumns) {
        List<AppContextLink> contextLinks = new ArrayList<>();

        for (Map.Entry<String, LinkNeed> entry : new TreeMap<>(links).entrySet()) {
            String columnName = AppDataTableBindingRules.toColumnKey(entry.getKey());
            LinkNeed link = entry.getValue();

            Map<String, ColumnType> linkedColumns = link.columns();
            Map<String, ColumnType> columns = new TreeMap<>();

            for (Map.Entry<String, ColumnType> columnEntry : linkedColumns.entrySet()) {
                columns.put(AppDataTableBindingRules.toColumnKey(columnEntry.getKey()), columnEntry.getValue());
            }

            contextLinks.add(
                new AppContextLink(
                    columnName, link.tableName(), columns, AppDataTableBindingRules.toColumnKey(link.labelColumn()),
                    writableColumns.contains(columnName)));
        }

        return contextLinks;
    }

    private static List<String> getOperations(Set<AppDataTableOperation> operations) {
        List<String> names = new ArrayList<>();

        for (AppDataTableOperation operation : AppDataTableOperation.values()) {
            if (operations.contains(operation)) {
                names.add(switch (operation) {
                    case READ -> "rows";
                    case CREATE -> "insert";
                    case UPDATE -> "update";
                    case DELETE -> "remove";
                });
            }
        }

        return names;
    }

    private static ByteChefAppUiRun getRun(ToolContext toolContext) {
        Map<String, Object> context = toolContext.getContext();

        if (context.get(TOOL_CONTEXT_RUN_KEY) instanceof ByteChefAppUiRun run) {
            return run;
        }

        throw ByteChefAppToolChecks.newRefusal("No app was chosen for this run");
    }

    private static List<AppContextTable> getTables(ByteChefAppBuilderStateDTO state) {
        return state.tables()
            .stream()
            .map(ByteChefAppUiSourceTools::toTable)
            .toList();
    }

    private static List<AppContextWorkflow> getWorkflows(ByteChefAppBuilderStateDTO state) {
        ByteChefAppPlanDTO plan = state.plan();
        Map<String, String> purposes = new HashMap<>();

        for (PlannedWorkflow workflow : plan.workflows()) {
            purposes.put(workflow.key(), workflow.purpose());
        }

        List<AppContextWorkflow> workflows = new ArrayList<>();

        for (NeededWorkflow workflow : state.workflows()) {
            String key = workflow.key();

            workflows.add(
                new AppContextWorkflow(
                    key, workflow.name(), purposes.get(key),
                    workflow.name() == null ? Status.UNAVAILABLE : Status.READY, workflow.inputSchema(),
                    workflow.outputSchema()));
        }

        for (String key : state.pendingWorkflowKeys()) {
            workflows.add(new AppContextWorkflow(key, null, purposes.get(key), Status.PLANNED, null, null));
        }

        return workflows;
    }

    private static boolean mayPause(AppAgentAbilitiesDTO abilities) {
        if (abilities.state() != State.AVAILABLE || abilities.mayAskByItself()) {
            return true;
        }

        return abilities.tools()
            .stream()
            .anyMatch(
                tool -> tool.approval() != Approval.NONE ||
                    tool.kind() == Kind.AGENT && tool.state() != State.AVAILABLE);
    }

    private static AbstractException toSaveFailure(AbstractException exception, ByteChefAppUiRun run) {
        if (isAppError(exception, AppErrorType.SOURCE_CHANGED)) {
            return withHint(
                exception, run.canReadContextAgain() ? READ_AGAIN_HINT : SOURCE_KEEPS_CHANGING_HINT,
                AppErrorType.SOURCE_CHANGED);
        }

        if (isAppError(exception, AppErrorType.SOURCE_FILE_NOT_FOUND)) {
            return withHint(exception, SOURCE_FILE_GONE_HINT, AppErrorType.SOURCE_FILE_NOT_FOUND);
        }

        if (isAppError(exception, AppErrorType.SOURCE_NOT_ACCEPTED)) {
            return withHint(exception, STOP_HINT, AppErrorType.SOURCE_NOT_ACCEPTED);
        }

        if (isAppError(exception, AppErrorType.APP_DRAFT_NOT_ACCEPTED)) {
            return withHint(exception, STOP_HINT, AppErrorType.APP_DRAFT_NOT_ACCEPTED);
        }

        return exception;
    }

    private static boolean isAppError(AbstractException exception, AppErrorType errorType) {
        return exception.getEntityClass() == App.class && exception.getErrorKey() == errorType.getErrorKey();
    }

    private static AppContextTable toTable(NeededTable table) {
        Set<AppDataTableOperation> operations = table.operations();
        Set<String> writableColumns = new HashSet<>();

        if (operations.contains(AppDataTableOperation.CREATE) || operations.contains(AppDataTableOperation.UPDATE)) {
            for (String writableColumn : table.writableColumns()) {
                writableColumns.add(AppDataTableBindingRules.toColumnKey(writableColumn));
            }
        }

        boolean readable = operations.contains(AppDataTableOperation.READ);
        Map<String, ColumnType> tableColumns = table.columns();
        List<AppContextColumn> columns = new ArrayList<>();

        for (Map.Entry<String, ColumnType> entry : tableColumns.entrySet()) {
            String columnName = AppDataTableBindingRules.toColumnKey(entry.getKey());

            columns.add(
                new AppContextColumn(columnName, entry.getValue(), readable, writableColumns.contains(columnName)));
        }

        String ownerColumn = table.ownerColumn();

        return new AppContextTable(
            table.key(), columns, getOperations(operations),
            ownerColumn == null ? null : AppDataTableBindingRules.toColumnKey(ownerColumn),
            getLinks(table.links(), writableColumns));
    }

    private static ConfigurationException withHint(AbstractException exception, String hint, AppErrorType errorType) {
        return new ConfigurationException(exception.getMessage() + ". " + hint, exception, errorType);
    }

    @SuppressFBWarnings("EI")
    public record AppContext(
        String name, @Nullable String description, List<String> screens, List<AppContextTable> tables,
        List<AppContextWorkflow> workflows, List<AppContextAgent> agents, @Nullable Boolean workflowsDeployed,
        @Nullable String currentSource, @Nullable String sourceSha256) {
    }

    public record AppContextAgent(
        String key, @Nullable String label, AppContextAgentStatus status, boolean remembers, boolean mayPause) {
    }

    public enum AppContextAgentStatus {
        NOT_CONFIRMED, NOT_DEPLOYED, READY, UNAVAILABLE
    }

    public record AppContextColumn(String name, ColumnType type, boolean readable, boolean writable) {
    }

    @SuppressFBWarnings("EI")
    public record AppContextLink(
        String column, String tableName, Map<String, ColumnType> columns, String labelColumn, boolean writable) {
    }

    @SuppressFBWarnings("EI")
    public record AppContextTable(
        String key, List<AppContextColumn> columns, List<String> operations,
        @Nullable String ownerColumn, @JsonInclude(JsonInclude.Include.NON_EMPTY) List<AppContextLink> links) {
    }

    public record AppContextWorkflow(
        String key, @Nullable String name, @Nullable String purpose, Status status, @Nullable String inputSchema,
        @Nullable String outputSchema) {

        public enum Status {
            PLANNED, READY, UNAVAILABLE
        }
    }

    public record SavedAppSource(String sourceSha256) {
    }
}
