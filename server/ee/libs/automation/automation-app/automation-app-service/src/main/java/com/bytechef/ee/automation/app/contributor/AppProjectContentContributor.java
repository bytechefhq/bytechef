/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.contributor;

import com.bytechef.automation.configuration.contributor.ProjectContentContributor;
import com.bytechef.ee.automation.app.facade.AppProjectContents;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppProjectContentContributor implements ProjectContentContributor {

    private final AppProjectContents appProjectContents;

    @SuppressFBWarnings("EI")
    public AppProjectContentContributor(@Lazy AppProjectContents appProjectContents) {
        this.appProjectContents = appProjectContents;
    }

    @Override
    public Map<String, byte[]> exportProjectContent(long projectId, int projectVersion) {
        return appProjectContents.export(projectId, projectVersion);
    }

    @Override
    public String getContentDirectory() {
        return AppProjectContents.CONTENT_DIRECTORY;
    }

    @Override
    public Set<Long> getProjectIdsWithDeployableContent(@Nullable Long workspaceId) {
        return appProjectContents.getProjectIdsWithApps(workspaceId);
    }

    @Override
    public Set<Long> getProjectIdsWithPublishableContent(Collection<Long> projectIds) {
        return appProjectContents.getProjectIdsWithAcceptedApps(projectIds);
    }

    @Override
    public boolean hasProjectVersionContent(long projectId, int projectVersion) {
        return appProjectContents.hasVersionApps(projectId, projectVersion);
    }

    @Override
    public void importProjectContent(long projectId, long workspaceId, Map<String, byte[]> files) {
        appProjectContents.importFiles(projectId, files);
    }

    @Override
    public boolean isCodeProjectSupported() {
        return true;
    }

    @Override
    public List<String> getProjectContentPublishBlockers(long projectId) {
        return appProjectContents.getPublishBlockers(projectId);
    }

    @Override
    public boolean isProjectContentPublishable(long projectId) {
        List<String> publishBlockers = appProjectContents.getPublishBlockers(projectId);

        return publishBlockers.isEmpty();
    }

    @Override
    public void onProjectDuplicated(long sourceProjectId, long duplicateProjectId) {
        appProjectContents.duplicate(sourceProjectId, duplicateProjectId);
    }

    @Override
    public void pullProjectContent(long projectId, Map<String, byte[]> files) {
        appProjectContents.importFiles(projectId, files);
    }

    @Override
    public void restoreProjectContent(long projectId, int projectVersion) {
        appProjectContents.restore(projectId, projectVersion);
    }

    @Override
    public void restoreProjectWorkflowContent(long projectId, int projectVersion, String workflowUuid) {
    }
}
