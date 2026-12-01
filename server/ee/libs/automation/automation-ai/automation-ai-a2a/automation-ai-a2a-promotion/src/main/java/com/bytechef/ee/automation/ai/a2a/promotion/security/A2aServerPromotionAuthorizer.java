/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.ai.a2a.promotion.security;

import com.bytechef.automation.ai.a2a.domain.A2aServer;
import com.bytechef.automation.ai.a2a.service.A2aServerService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class A2aServerPromotionAuthorizer {

    private final A2aServerService a2aServerService;

    @SuppressFBWarnings("EI")
    public A2aServerPromotionAuthorizer(A2aServerService a2aServerService) {
        this.a2aServerService = a2aServerService;
    }

    public long workspaceIdOfA2aServer(long a2aServerId) {
        A2aServer a2aServer;

        try {
            a2aServer = a2aServerService.getA2aServer(a2aServerId);
        } catch (IllegalArgumentException illegalArgumentException) {
            throw new AccessDeniedException("Access Denied", illegalArgumentException);
        }

        Long workspaceId = a2aServer.getWorkspaceId();

        if (workspaceId == null) {
            throw new AccessDeniedException("Access Denied");
        }

        return workspaceId;
    }
}
