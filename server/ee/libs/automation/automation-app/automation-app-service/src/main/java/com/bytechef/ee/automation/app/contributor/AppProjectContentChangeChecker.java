/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.contributor;

import com.bytechef.automation.configuration.contributor.ProjectContentChangeChecker;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.ee.automation.app.util.AppHashes;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@Transactional(readOnly = true)
@ConditionalOnEEVersion
public class AppProjectContentChangeChecker implements ProjectContentChangeChecker {

    private final AppService appService;
    private final AppVersionService appVersionService;

    @SuppressFBWarnings("EI")
    public AppProjectContentChangeChecker(AppService appService, AppVersionService appVersionService) {
        this.appService = appService;
        this.appVersionService = appVersionService;
    }

    @Override
    public boolean hasUnpublishedChanges(long projectId, int draftProjectVersion, int publishedProjectVersion) {
        Map<Long, AppVersion> publishedAppVersions = new HashMap<>();

        for (AppVersion appVersion : appVersionService.getProjectAppVersions(projectId, publishedProjectVersion)) {
            publishedAppVersions.put(appVersion.getAppId(), appVersion);
        }

        for (App app : appService.getProjectApps(projectId)) {
            AppVersion publishedAppVersion = publishedAppVersions.remove(app.getId());

            if (isChanged(app, publishedAppVersion)) {
                return true;
            }
        }

        return !publishedAppVersions.isEmpty();
    }

    private static boolean hasSameSchemas(AppNeeds acceptedNeeds, AppNeeds publishedNeeds) {
        Map<String, WorkflowNeed> acceptedWorkflowNeeds = acceptedNeeds.workflows();
        Map<String, WorkflowNeed> publishedWorkflowNeeds = publishedNeeds.workflows();

        return acceptedWorkflowNeeds.equals(publishedWorkflowNeeds);
    }

    private static boolean isChanged(App app, @Nullable AppVersion publishedAppVersion) {
        AppNeeds acceptedNeeds = app.getAcceptedNeeds();

        if (acceptedNeeds == null || !app.hasAcceptedContent()) {
            return publishedAppVersion != null;
        }

        if (publishedAppVersion == null) {
            return true;
        }

        String acceptedNeedsSha256 = AppNeedRules.hash(acceptedNeeds);
        AppNeeds publishedNeeds = publishedAppVersion.getNeeds();

        String publishedNeedsSha256 = AppNeedRules.hash(publishedNeeds);

        return !AppHashes.isEqual(acceptedNeedsSha256, publishedNeedsSha256) ||
            !hasSameSchemas(acceptedNeeds, publishedNeeds) ||
            !Objects.equals(app.getAcceptedSourceHash(), publishedAppVersion.getSourceHash()) ||
            !Objects.equals(app.getAcceptedGitCommitSha(), publishedAppVersion.getGitCommitSha());
    }
}
