/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.audit.AppAuditEvent;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.dto.ConfirmedNeedsDTO;
import com.bytechef.ee.automation.app.dto.MissingNeedDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.reach.AppLiveVersions;
import com.bytechef.ee.automation.app.service.AppAgentService;
import com.bytechef.ee.automation.app.service.AppApiCollectionService;
import com.bytechef.ee.automation.app.service.AppConnectionService;
import com.bytechef.ee.automation.app.service.AppDataTableService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.ee.automation.app.service.AppWorkflowService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class AppConfirmedNeedsFacadeImpl implements AppConfirmedNeedsFacade {

    private static final String APP_INSTANCE_ID = "appInstanceId";

    private final AppAgentService appAgentService;
    private final AppApiCollectionService appApiCollectionService;
    private final AppAuditPublisher appAuditPublisher;
    private final AppConnectionService appConnectionService;
    private final AppDataTableService appDataTableService;
    private final AppInstanceService appInstanceService;
    private final AppLiveVersions appLiveVersions;
    private final AppNeedFillings appNeedFillings;
    private final AppService appService;
    private final AppVersionService appVersionService;
    private final AppWorkflowService appWorkflowService;

    @SuppressFBWarnings("EI")
    public AppConfirmedNeedsFacadeImpl(
        AppAgentService appAgentService, AppApiCollectionService appApiCollectionService,
        AppAuditPublisher appAuditPublisher,
        AppConnectionService appConnectionService, AppDataTableService appDataTableService,
        AppInstanceService appInstanceService, AppLiveVersions appLiveVersions, AppNeedFillings appNeedFillings,
        AppService appService,
        AppVersionService appVersionService, AppWorkflowService appWorkflowService) {

        this.appAgentService = appAgentService;
        this.appApiCollectionService = appApiCollectionService;
        this.appAuditPublisher = appAuditPublisher;
        this.appConnectionService = appConnectionService;
        this.appDataTableService = appDataTableService;
        this.appInstanceService = appInstanceService;
        this.appLiveVersions = appLiveVersions;
        this.appNeedFillings = appNeedFillings;
        this.appService = appService;
        this.appVersionService = appVersionService;
        this.appWorkflowService = appWorkflowService;
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppInstanceAccess(#appInstanceId) and hasPermission(#appInstanceId, " +
        "'AppInstance', 'APP_MANAGE')")
    public ConfirmedNeedsDTO confirm(long appInstanceId, int projectVersion, AppNeedChoices choices) {
        AppInstance appInstance = lockAppInstance(appInstanceId);

        App app = appService.getApp(appInstance.getAppId());
        AppVersion appVersion = getAppVersion(appInstance, projectVersion);

        appNeedFillings.fill(app, appInstance, appVersion.getNeeds(), choices, projectVersion);

        List<AppNeeds> liveNeeds = getLiveNeeds(appInstance);

        liveNeeds.forEach(needs -> appNeedFillings.checkTableConflicts(appInstance, needs));

        appAuditPublisher.publish(
            AppAuditEvent.APP_NEEDS_CONFIRMED, app.getId(),
            Map.of(APP_INSTANCE_ID, appInstanceId, "projectVersion", projectVersion));

        return appNeedFillings.getConfirmedNeedsDTO(appInstance, liveNeeds);
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppInstanceAccess(#appInstanceId) and hasPermission(#appInstanceId, " +
        "'AppInstance', 'APP_VIEW')")
    @Transactional(readOnly = true)
    public ConfirmedNeedsDTO getConfirmedNeeds(long appInstanceId) {
        AppInstance appInstance = getDeployedAppInstance(appInstanceId);

        return appNeedFillings.getConfirmedNeedsDTO(appInstance, getLiveNeeds(appInstance));
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppInstanceAccess(#appInstanceId) and hasPermission(#appInstanceId, " +
        "'AppInstance', 'APP_VIEW')")
    @Transactional(readOnly = true)
    public List<MissingNeedDTO> getMissingNeeds(long appInstanceId, int projectVersion) {
        AppInstance appInstance = getDeployedAppInstance(appInstanceId);

        AppVersion appVersion = getAppVersion(appInstance, projectVersion);

        return appNeedFillings.getMissingNeedDTOs(appInstance, appVersion.getNeeds());
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppInstanceAccess(#appInstanceId) and hasPermission(#appInstanceId, " +
        "'AppInstance', 'APP_MANAGE')")
    public ConfirmedNeedsDTO withdraw(long appInstanceId, String kind, String key, String needHash) {
        AppInstance appInstance = lockAppInstance(appInstanceId);

        boolean withdrawn = switch (kind) {
            case AppNeedFillings.AGENT -> appAgentService.withdraw(appInstanceId, key, needHash);
            case AppNeedFillings.API_COLLECTION -> appApiCollectionService.withdraw(appInstanceId, key, needHash);
            case AppNeedFillings.CONNECTION -> appConnectionService.withdraw(appInstanceId, key, needHash);
            case AppNeedFillings.TABLE -> appDataTableService.withdraw(appInstanceId, key, needHash);
            case AppNeedFillings.WORKFLOW -> appWorkflowService.withdraw(appInstanceId, key, needHash);
            default -> throw new ConfigurationException(
                "Unknown kind of need '%s'".formatted(kind), AppErrorType.APP_NEEDS_INVALID);
        };

        if (withdrawn) {
            Map<String, Object> data = new HashMap<>();

            data.put(APP_INSTANCE_ID, appInstanceId);
            data.put("kind", kind);
            data.put("key", key);
            data.put("needHash", needHash);

            appAuditPublisher.publish(AppAuditEvent.APP_NEED_WITHDRAWN, appInstance.getAppId(), data);
        }

        return appNeedFillings.getConfirmedNeedsDTO(appInstance, getLiveNeeds(appInstance));
    }

    private AppVersion getAppVersion(AppInstance appInstance, int projectVersion) {
        return appVersionService.fetchAppVersion(appInstance.getAppId(), projectVersion)
            .orElseThrow(() -> new ConfigurationException(
                "Project version %s has no version of the app".formatted(projectVersion),
                AppErrorType.APP_VERSION_NOT_FOUND));
    }

    private AppInstance getDeployedAppInstance(long appInstanceId) {
        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);

        AppInstanceStatusChecks.checkNotPreview(appInstance);

        return appInstance;
    }

    private List<AppNeeds> getLiveNeeds(AppInstance appInstance) {
        return appLiveVersions.getLiveAppVersions(appInstance)
            .stream()
            .map(AppVersion::getNeeds)
            .toList();
    }

    private AppInstance lockAppInstance(long appInstanceId) {
        AppInstance appInstance = getDeployedAppInstance(appInstanceId);

        appService.lockApp(appInstance.getAppId());
        appInstanceService.lockAppInstance(appInstanceId);

        return appInstanceService.getAppInstance(appInstanceId);
    }
}
