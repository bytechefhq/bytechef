/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.dto.AppDeploymentDTO;
import com.bytechef.ee.automation.app.dto.AppVersionDTO;
import com.bytechef.ee.automation.app.dto.MovedLinkDTO;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppDeploymentFacade {

    int DEFAULT_LIST_LIMIT = 50;

    int MAX_LIST_LIMIT = 200;

    /**
     * Asks the provider to stop a deployment that has not reached a terminal status and marks it {@code CANCELED}. A
     * terminal deployment is never changed.
     */
    AppDeploymentDTO cancel(long appInstanceId, long appDeploymentId);

    Optional<AppDeploymentDTO> getCurrentDeployment(long appInstanceId);

    Map<Long, AppDeploymentDTO> getCurrentDeployments(Collection<Long> appInstanceIds);

    AppDeploymentDTO getDeployment(long appInstanceId, long appDeploymentId);

    List<AppDeploymentDTO> getDeployments(long appInstanceId, int limit);

    Map<Long, List<AppDeploymentDTO>> getDeployments(Collection<Long> appInstanceIds, int limit);

    /**
     * The link columns that no longer point to the confirmed table, or are gone, and that the live version of an
     * instance uses. Instances without such a column, and instances the caller may not see, are left out.
     */
    Map<Long, List<MovedLinkDTO>> getMovedLinks(Collection<Long> appInstanceIds);

    /**
     * Whether a deployment provider is installed for the hosting target, so an instance of it can be deployed once it
     * has a deployment connection.
     */
    boolean isDeploymentProviderAvailable(AppHostingTarget hostingTarget);

    AppDeploymentDTO recordDeployment(long appInstanceId, String gitCommitSha, @Nullable String url);

    List<AppVersionDTO> getAppVersions(long appId);

    AppDeploymentDTO retry(long appInstanceId);
}
