/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.web.graphql;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.ee.ai.hub.facade.AiHubToolApprovalFacade;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.graphql.test.autoconfigure.GraphQlTest;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = {
    AiHubGraphQlTestConfiguration.class, AiHubToolApprovalGraphQlController.class
})
@GraphQlTest(
    controllers = AiHubToolApprovalGraphQlController.class,
    properties = {
        "bytechef.ai.copilot.enabled=true", "bytechef.ai.hub.enabled=true", "bytechef.coordinator.enabled=true",
        "bytechef.edition=ee", "spring.graphql.schema.locations=classpath*:/graphql/"
    })
class AiHubToolApprovalGraphQlControllerIntTest {

    private static final Instant EXPIRES_AT = Instant.parse("2026-09-03T00:00:00Z");

    @Autowired
    private GraphQlTester graphQlTester;

    @MockitoBean
    private AiHubToolApprovalFacade toolApprovalFacade;

    @Test
    void testApprovalsResolveTheirStatusAndInstantsAsEpochMillis() {
        AiHubToolApproval approval = approval(AiHubToolApproval.Status.APPROVED);

        when(toolApprovalFacade.list(7L, 10L)).thenReturn(List.of(approval));

        GraphQlTester.Response response = graphQlTester
            .document("{ aiHubToolApprovals(workspaceId: \"7\", chatId: \"10\") { id status expiresAt } }")
            .execute();

        response.path("aiHubToolApprovals[0].status")
            .entity(String.class)
            .isEqualTo("APPROVED");
        response.path("aiHubToolApprovals[0].expiresAt")
            .entity(Long.class)
            .isEqualTo(EXPIRES_AT.toEpochMilli());
    }

    @Test
    void testResolveApprovalReturnsTheResolution() {
        AiHubToolApprovalFacade.Resolution resolution = new AiHubToolApprovalFacade.Resolution(
            approval(AiHubToolApproval.Status.APPROVED), "run-1");

        when(toolApprovalFacade.resolve(7L, 99L, true, "looks fine")).thenReturn(resolution);

        GraphQlTester.Response response = graphQlTester
            .document(
                "mutation { resolveAiHubToolApproval(workspaceId: \"7\", approvalId: \"99\", approved: true, "
                    + "comment: \"looks fine\") { approval { id status } runId } }")
            .execute();

        response.path("resolveAiHubToolApproval.approval.status")
            .entity(String.class)
            .isEqualTo("APPROVED");
        response.path("resolveAiHubToolApproval.runId")
            .entity(String.class)
            .isEqualTo("run-1");

        verify(toolApprovalFacade).resolve(7L, 99L, true, "looks fine");
    }

    private static AiHubToolApproval approval(AiHubToolApproval.Status status) {
        AiHubToolApproval approval = mock(AiHubToolApproval.class);

        when(approval.getId()).thenReturn(99L);
        when(approval.getStatus()).thenReturn(status);
        when(approval.getExpiresAt()).thenReturn(EXPIRES_AT);

        return approval;
    }
}
