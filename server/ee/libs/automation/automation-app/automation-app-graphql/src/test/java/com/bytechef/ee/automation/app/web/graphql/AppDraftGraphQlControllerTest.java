/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.graphql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.dto.AppCommitDTO;
import com.bytechef.ee.automation.app.dto.AppDraftDTO;
import com.bytechef.ee.automation.app.dto.AppNeedsProposalDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppDraftFacade;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ApiCollectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ConnectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import com.bytechef.ee.automation.app.needs.AppServerSetValueType;
import com.bytechef.ee.automation.app.web.graphql.AppDataTableGraphQlController.AppServerSetValueInput;
import com.bytechef.ee.automation.app.web.graphql.AppDataTableGraphQlController.AppServerSetValueResponse;
import com.bytechef.ee.automation.app.web.graphql.AppDraftGraphQlController.AppAgentNeedInput;
import com.bytechef.ee.automation.app.web.graphql.AppDraftGraphQlController.AppAgentNeedResponse;
import com.bytechef.ee.automation.app.web.graphql.AppDraftGraphQlController.AppApiCollectionNeed;
import com.bytechef.ee.automation.app.web.graphql.AppDraftGraphQlController.AppConnectionNeed;
import com.bytechef.ee.automation.app.web.graphql.AppDraftGraphQlController.AppDataTableNeedColumn;
import com.bytechef.ee.automation.app.web.graphql.AppDraftGraphQlController.AppDataTableNeedInput;
import com.bytechef.ee.automation.app.web.graphql.AppDraftGraphQlController.AppDataTableNeedLink;
import com.bytechef.ee.automation.app.web.graphql.AppDraftGraphQlController.AppDataTableNeedResponse;
import com.bytechef.ee.automation.app.web.graphql.AppDraftGraphQlController.AppDraftResponse;
import com.bytechef.ee.automation.app.web.graphql.AppDraftGraphQlController.AppNeedsInput;
import com.bytechef.ee.automation.app.web.graphql.AppDraftGraphQlController.AppNeedsProposalResponse;
import com.bytechef.ee.automation.app.web.graphql.AppDraftGraphQlController.AppNeedsResponse;
import com.bytechef.ee.automation.app.web.graphql.AppDraftGraphQlController.AppWorkflowNeed;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.lang.reflect.Method;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AppDraftGraphQlControllerTest {

    private static final AppApiCollectionNeed API_COLLECTION_NEED = new AppApiCollectionNeed(
        "billing", "Billing", List.of("GET /invoices"));
    private static final long APP_ID = 5L;
    private static final List<AppDataTableNeedColumn> COLUMNS = List.of(
        new AppDataTableNeedColumn("item", ColumnType.STRING), new AppDataTableNeedColumn("status", ColumnType.STRING));
    private static final AppConnectionNeed CONNECTION_NEED = new AppConnectionNeed(
        "chat", "slack", 1, List.of("sendMessage"), List.of("search"), true, List.of("GET"));
    private static final UUID PROJECT_UUID = UUID.fromString("5c1d2f60-9a53-4c5e-8a41-3f7b8e2d0001");
    private static final AppAgentNeedInput AGENT_NEED_INPUT = new AppAgentNeedInput(
        "helper", PROJECT_UUID.toString(), "agent-uuid");
    private static final AppAgentNeedResponse AGENT_NEED_RESPONSE = new AppAgentNeedResponse(
        "helper", PROJECT_UUID.toString(), "agent-uuid", null);
    private static final AppNeeds NEEDS = new AppNeeds(
        Map.of("approve", new WorkflowNeed(PROJECT_UUID, "workflow-uuid", Map.of("type", "object"), null)),
        Map.of(
            "stock",
            new TableNeed(
                "stock", Map.of("item", ColumnType.STRING, "status", ColumnType.STRING),
                Set.of(AppDataTableOperation.CREATE, AppDataTableOperation.READ), null, List.of("item"),
                Map.of("status", new AppServerSetValue(AppServerSetValueType.CONSTANT, "Waiting")))),
        Map.of(
            "chat", new ConnectionNeed("slack", 1, List.of("sendMessage"), List.of("search"), true, List.of("GET"))),
        Map.of("billing", new ApiCollectionNeed("Billing", List.of("GET /invoices"))),
        Map.of("helper", new AgentNeed(PROJECT_UUID, "agent-uuid", null)));
    private static final AppWorkflowNeed WORKFLOW_NEED = new AppWorkflowNeed(
        "approve", PROJECT_UUID.toString(), "workflow-uuid", Map.of("type", "object"), null);

    private AppDraftFacade appDraftFacade;
    private AppDraftGraphQlController controller;

    @BeforeEach
    void beforeEach() {
        appDraftFacade = mock(AppDraftFacade.class);

        controller = new AppDraftGraphQlController(appDraftFacade);
    }

    @Test
    void testControllerOwnsNoAuthorization() {
        for (Method method : AppDraftGraphQlController.class.getDeclaredMethods()) {
            assertThat(method.getAnnotation(PreAuthorize.class)).isNull();
        }
    }

    @Test
    void testAppDraft() {
        when(appDraftFacade.getDraft(APP_ID)).thenReturn(newAppDraft());

        AppNeedsResponse needsResponse = new AppNeedsResponse(
            List.of(WORKFLOW_NEED),
            List.of(
                new AppDataTableNeedResponse(
                    "stock", "stock", COLUMNS, List.of(AppDataTableOperation.READ, AppDataTableOperation.CREATE), null,
                    List.of("item"),
                    List.of(new AppServerSetValueResponse("status", AppServerSetValueType.CONSTANT, "Waiting")),
                    List.of())),
            List.of(CONNECTION_NEED), List.of(API_COLLECTION_NEED), List.of(AGENT_NEED_RESPONSE));

        assertThat(controller.appDraft(APP_ID)).isEqualTo(
            new AppDraftResponse(
                APP_ID, AppKind.STANDALONE, false, "2026-01-01T00:00:00Z", needsResponse, "needs-hash",
                "full-needs-hash", false, new AppNeedsProposalResponse("editor@localhost.com", "2026-01-02T00:00:00Z"),
                null,
                "accepted-needs-hash", "source-hash", false, "accepted-source-hash", "main", "commit", "release",
                "accepted-commit"));
    }

    @Test
    void testAcceptAppDraft() {
        when(appDraftFacade.accept(APP_ID, "source-hash", "accepted-source-hash", "needs-hash"))
            .thenReturn(newAppDraft());

        AppDraftResponse response = controller.acceptAppDraft(
            APP_ID, "source-hash", "accepted-source-hash", "needs-hash");

        assertThat(response.appId()).isEqualTo(APP_ID);
    }

    @Test
    void testDiscardAppNeedsProposal() {
        when(appDraftFacade.discardProposal(APP_ID, "full-needs-hash")).thenReturn(newAppDraft());

        AppDraftResponse response = controller.discardAppNeedsProposal(APP_ID, "full-needs-hash");

        assertThat(response.appId()).isEqualTo(APP_ID);
    }

    @Test
    void testUpdateAppNeedsWithTheHashItStartedFrom() {
        when(appDraftFacade.updateNeeds(APP_ID, AppNeeds.empty(), "full-needs-hash")).thenReturn(newAppDraft());

        controller.updateAppNeeds(
            APP_ID, new AppNeedsInput(List.of(), List.of(), List.of(), List.of(), List.of()), "full-needs-hash");

        verify(appDraftFacade).updateNeeds(APP_ID, AppNeeds.empty(), "full-needs-hash");
    }

    @Test
    void testSetAppCommit() {
        AppCommitDTO appCommit = new AppCommitDTO("main", "commit", true);

        when(appDraftFacade.setCommit(APP_ID, "main", "commit")).thenReturn(appCommit);

        assertThat(controller.setAppCommit(APP_ID, "main", "commit")).isEqualTo(appCommit);
    }

    @Test
    void testUpdateAppNeeds() {
        when(appDraftFacade.updateNeeds(APP_ID, NEEDS)).thenReturn(newAppDraft());

        controller.updateAppNeeds(
            APP_ID,
            new AppNeedsInput(
                List.of(WORKFLOW_NEED),
                List.of(
                    new AppDataTableNeedInput(
                        "stock", "stock", COLUMNS, List.of(AppDataTableOperation.CREATE, AppDataTableOperation.READ),
                        null, List.of("item"),
                        List.of(new AppServerSetValueInput("status", AppServerSetValueType.CONSTANT, "Waiting")),
                        null)),
                List.of(CONNECTION_NEED), List.of(API_COLLECTION_NEED), List.of(AGENT_NEED_INPUT)),
            null);

        verify(appDraftFacade).updateNeeds(APP_ID, NEEDS);
    }

    @Test
    void testUpdateAppNeedsKeepsTheHashWhateverTheOrderOfTheLinks() {
        AppDataTableNeedLink customerLink = new AppDataTableNeedLink(
            "customer", "customers", List.of(new AppDataTableNeedColumn("name", ColumnType.STRING)), "name");
        AppDataTableNeedLink productLink = new AppDataTableNeedLink(
            "product", "products", List.of(new AppDataTableNeedColumn("title", ColumnType.STRING)), "title");
        ArgumentCaptor<AppNeeds> needsCaptor = ArgumentCaptor.forClass(AppNeeds.class);

        when(appDraftFacade.updateNeeds(eq(APP_ID), any())).thenReturn(newAppDraft());

        controller.updateAppNeeds(APP_ID, newLinkedNeedsInput(List.of(customerLink, productLink)), null);
        controller.updateAppNeeds(APP_ID, newLinkedNeedsInput(List.of(productLink, customerLink)), null);

        verify(appDraftFacade, times(2)).updateNeeds(eq(APP_ID), needsCaptor.capture());

        List<AppNeeds> capturedNeeds = needsCaptor.getAllValues();

        AppNeeds needs = capturedNeeds.getFirst();

        TableNeed tableNeed = needs.tables()
            .get("orders");

        assertThat(tableNeed.links()).containsOnly(
            Map.entry("customer", new LinkNeed("customers", Map.of("name", ColumnType.STRING), "name")),
            Map.entry("product", new LinkNeed("products", Map.of("title", ColumnType.STRING), "title")));
        assertThat(AppNeedRules.hash(capturedNeeds.getLast())).isEqualTo(AppNeedRules.hash(needs));
    }

    @Test
    void testUpdateAppNeedsRefusesAKeyListedTwice() {
        AppNeedsInput needs = new AppNeedsInput(
            List.of(), List.of(), List.of(CONNECTION_NEED, CONNECTION_NEED), List.of(), List.of());

        assertThatThrownBy(() -> controller.updateAppNeeds(APP_ID, needs, null)).isInstanceOfSatisfying(
            ConfigurationException.class,
            configurationException -> assertThat(configurationException.getErrorKey())
                .isEqualTo(AppErrorType.APP_BINDING_KEY_ALREADY_EXISTS.getErrorKey()));

        verifyNoInteractions(appDraftFacade);
    }

    @Test
    void testUpdateAppNeedsRefusesALinkColumnListedTwice() {
        AppDataTableNeedLink customerLink = new AppDataTableNeedLink(
            "customer", "customers", List.of(new AppDataTableNeedColumn("name", ColumnType.STRING)), "name");
        AppNeedsInput needs = newLinkedNeedsInput(List.of(customerLink, customerLink));

        assertThatThrownBy(() -> controller.updateAppNeeds(APP_ID, needs, null)).isInstanceOfSatisfying(
            ConfigurationException.class,
            configurationException -> assertThat(configurationException.getErrorKey())
                .isEqualTo(AppErrorType.APP_BINDING_KEY_ALREADY_EXISTS.getErrorKey()));

        verifyNoInteractions(appDraftFacade);
    }

    private static AppNeedsInput newLinkedNeedsInput(List<AppDataTableNeedLink> links) {
        return new AppNeedsInput(
            List.of(),
            List.of(
                new AppDataTableNeedInput(
                    "orders", "orders",
                    List.of(
                        new AppDataTableNeedColumn("customer", ColumnType.LINK),
                        new AppDataTableNeedColumn("product", ColumnType.LINK)),
                    List.of(AppDataTableOperation.READ), null, List.of(), List.of(), links)),
            List.of(), List.of(), List.of());
    }

    private static AppDraftDTO newAppDraft() {
        return new AppDraftDTO(
            APP_ID, AppKind.STANDALONE, false, Instant.parse("2026-01-01T00:00:00Z"), NEEDS, "needs-hash",
            "full-needs-hash", false,
            new AppNeedsProposalDTO(
                "editor@localhost.com", Instant.parse("2026-01-02T00:00:00Z"),
                new ByteChefAppPlanDTO(null, null, null, null, null, null), null),
            null,
            "accepted-needs-hash", "source-hash", false, "accepted-source-hash", false, "main", "commit", "release",
            "accepted-commit");
    }
}
