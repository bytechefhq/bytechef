/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.web.graphql;

import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.ee.ai.hub.facade.AiHubToolApprovalFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Controller
@ConditionalOnAiHub
public class AiHubToolApprovalGraphQlController {

    private final AiHubToolApprovalFacade toolApprovalFacade;

    @SuppressFBWarnings("EI")
    public AiHubToolApprovalGraphQlController(
        AiHubToolApprovalFacade toolApprovalFacade) {

        this.toolApprovalFacade = toolApprovalFacade;
    }

    @QueryMapping
    public List<AiHubToolApproval> aiHubToolApprovals(@Argument long workspaceId, @Argument long chatId) {
        return toolApprovalFacade.list(workspaceId, chatId);
    }

    @MutationMapping
    public AiHubToolApprovalFacade.Resolution resolveAiHubToolApproval(
        @Argument long workspaceId, @Argument long approvalId, @Argument boolean approved,
        @Argument @Nullable String comment) {

        return toolApprovalFacade.resolve(workspaceId, approvalId, approved, comment);
    }

    @SchemaMapping(typeName = "AiHubToolApproval", field = "status")
    public String toolApprovalStatus(AiHubToolApproval approval) {
        return approval.getStatus()
            .name();
    }

    @SchemaMapping(typeName = "AiHubToolApproval", field = "expiresAt")
    public long toolApprovalExpiresAt(AiHubToolApproval approval) {
        return approval.getExpiresAt()
            .toEpochMilli();
    }
}
