/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppAgent;
import com.bytechef.ee.automation.app.domain.AppApiCollection;
import com.bytechef.ee.automation.app.domain.AppConnection;
import com.bytechef.ee.automation.app.domain.AppDataTable;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.domain.AppWorkflow;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ApiCollectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ConnectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.needs.ConfirmedNeeds.Confirmed;
import com.bytechef.ee.automation.app.security.AppInstanceClients;
import com.bytechef.ee.automation.app.service.AppAgentService;
import com.bytechef.ee.automation.app.service.AppApiCollectionService;
import com.bytechef.ee.automation.app.service.AppConnectionService;
import com.bytechef.ee.automation.app.service.AppDataTableService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppWorkflowService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.security.domain.ResourceVisibility;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
class AppPreviews {

    private final AppAgentService appAgentService;
    private final AppApiCollectionService appApiCollectionService;
    private final AppConnectionService appConnectionService;
    private final AppDataTableService appDataTableService;
    private final AppInstanceClients appInstanceClients;
    private final AppInstanceService appInstanceService;
    private final AppNeedFillings appNeedFillings;
    private final AppWorkflowService appWorkflowService;

    @SuppressFBWarnings("EI")
    AppPreviews(
        AppAgentService appAgentService, AppApiCollectionService appApiCollectionService,
        AppConnectionService appConnectionService,
        AppDataTableService appDataTableService, AppInstanceClients appInstanceClients,
        AppInstanceService appInstanceService, AppNeedFillings appNeedFillings,
        AppWorkflowService appWorkflowService) {

        this.appAgentService = appAgentService;
        this.appApiCollectionService = appApiCollectionService;
        this.appConnectionService = appConnectionService;
        this.appDataTableService = appDataTableService;
        this.appInstanceClients = appInstanceClients;
        this.appInstanceService = appInstanceService;
        this.appNeedFillings = appNeedFillings;
        this.appWorkflowService = appWorkflowService;
    }

    AppInstance getPreview(App app) {
        Optional<AppInstance> preview = appInstanceService.fetchPreview(app.getId());

        if (preview.isPresent()) {
            return preview.get();
        }

        AppInstance appInstance = new AppInstance();

        boolean byteChef = app.getKind() == AppKind.BYTECHEF;

        appInstance.setAppId(app.getId());
        appInstance.setEnabled(true);
        appInstance.setHostingTarget(byteChef ? AppHostingTarget.BYTECHEF : AppHostingTarget.SELF_HOSTED);
        appInstance.setOwnerUserId(app.getOwnerUserId());
        appInstance.setUserAuthMode(
            AppInstanceByteChefRules.resolveDefaultUserAuthMode(appInstance.getHostingTarget(), appInstanceClients));
        appInstance.setVisibility(ResourceVisibility.WORKSPACE);

        return appInstanceService.create(appInstance);
    }

    void synchronize(App app) {
        Optional<AppInstance> fetchedPreview = appInstanceService.fetchPreview(app.getId());

        if (fetchedPreview.isEmpty()) {
            return;
        }

        AppInstance preview = fetchedPreview.get();
        long previewId = preview.getId();
        AppNeeds acceptedNeeds = app.getAcceptedNeeds();

        if (acceptedNeeds == null) {
            acceptedNeeds = AppNeeds.empty();
        }

        for (AppApiCollection row : appApiCollectionService.getConfirmedRows(previewId)) {
            ApiCollectionNeed need = acceptedNeeds.apiCollections()
                .get(row.getKey());

            if (need == null || !Objects.equals(need.name(), readNeed(row.getNeed(), ApiCollectionNeed.class)
                .name()) ||
                !appNeedFillings.fitsShape(preview, AppNeedFillings.API_COLLECTION, need, row.getApiCollectionId())) {

                appApiCollectionService.withdraw(previewId, row.getKey(), row.getNeedHash());
            } else {
                appApiCollectionService.withdraw(previewId, row.getKey(), row.getNeedHash());
                appApiCollectionService.confirm(previewId, row.getKey(), need, row.getApiCollectionId());
            }
        }

        for (AppConnection row : appConnectionService.getConfirmedRows(previewId)) {
            ConnectionNeed need = acceptedNeeds.connections()
                .get(row.getBindingKey());

            if (need == null || !appNeedFillings.fitsShape(
                preview, AppNeedFillings.CONNECTION, need, row.getConnectionId())) {

                appConnectionService.withdraw(previewId, row.getBindingKey(), row.getNeedHash());
            } else {
                appConnectionService.withdraw(previewId, row.getBindingKey(), row.getNeedHash());
                appConnectionService.confirm(previewId, row.getBindingKey(), need, row.getConnectionId());
            }
        }

        for (AppDataTable row : appDataTableService.getConfirmedRows(previewId)) {
            TableNeed need = acceptedNeeds.tables()
                .get(row.getKey());

            TableNeed rowNeed = readNeed(row.getNeed(), TableNeed.class);

            Optional<Map<String, Long>> linkedDataTableIds = Optional.empty();

            if (need != null && Objects.equals(need.tableName(), rowNeed.tableName()) &&
                (AppInstanceAccessChecks.isByteChef(preview) || AppNeedRules.isWithin(need, rowNeed))) {

                linkedDataTableIds = appNeedFillings.fetchFittingLinkedTables(
                    preview, need,
                    new Confirmed<>(rowNeed, row.getDataTableId(), row.getLinkedDataTableIds()));
            }

            appDataTableService.withdraw(previewId, row.getKey(), row.getNeedHash());

            if (linkedDataTableIds.isPresent()) {
                appDataTableService.confirm(
                    previewId, row.getKey(), need, row.getDataTableId(), linkedDataTableIds.get());
            }
        }

        for (AppWorkflow row : appWorkflowService.getConfirmedRows(previewId)) {
            WorkflowNeed need = acceptedNeeds.workflows()
                .get(row.getWorkflowKey());
            WorkflowNeed rowNeed = readNeed(row.getNeed(), WorkflowNeed.class);

            if (need == null || !Objects.equals(need.projectUuid(), rowNeed.projectUuid()) ||
                !Objects.equals(need.workflowUuid(), rowNeed.workflowUuid()) ||
                !appNeedFillings.fitsShape(
                    preview, AppNeedFillings.WORKFLOW, need, row.getProjectDeploymentId())) {

                appWorkflowService.withdraw(previewId, row.getWorkflowKey(), row.getNeedHash());
            } else {
                appWorkflowService.withdraw(previewId, row.getWorkflowKey(), row.getNeedHash());
                appWorkflowService.confirm(previewId, row.getWorkflowKey(), need, row.getProjectDeploymentId());
            }
        }

        for (AppAgent row : appAgentService.getConfirmedRows(previewId)) {
            AgentNeed need = acceptedNeeds.agents()
                .get(row.getAgentKey());

            boolean fitting = need != null && AppNeedRules.isWithin(need, readNeed(row.getNeed(), AgentNeed.class)) &&
                appNeedFillings.fitsShape(preview, AppNeedFillings.AGENT, need, row.getProjectDeploymentId());

            if (fitting) {
                appAgentService.confirm(previewId, row.getAgentKey(), need, row.getProjectDeploymentId());
            } else {
                appAgentService.withdraw(previewId, row.getAgentKey(), row.getNeedHash());
            }
        }

        appNeedFillings.fill(app, preview, acceptedNeeds, AppNeedChoices.empty(), false);
    }

    private static <T> T readNeed(String need, Class<T> needClass) {
        return AppNeedFillings.readNeed(need, needClass);
    }
}
