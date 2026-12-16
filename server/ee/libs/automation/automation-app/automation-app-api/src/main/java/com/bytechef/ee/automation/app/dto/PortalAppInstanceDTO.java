/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.dto;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record PortalAppInstanceDTO(
    long id, String name, long workspaceId, String workspaceName, String url, @Nullable Instant lastUsedDate,
    long useCount) {

    public static final String VIEWER_PATH = "/app-viewer.html";

    public static String getViewerUrl(long appInstanceId) {
        return VIEWER_PATH + "?instance=" + appInstanceId;
    }
}
