/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.graphql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.dto.AppCommitDTO;
import com.bytechef.ee.automation.app.dto.AppDraftDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppDraftFacade;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.ApiCollectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ConnectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import com.bytechef.ee.automation.app.needs.AppServerSetValueType;
import com.bytechef.ee.automation.app.web.graphql.AppDataTableGraphQlController.AppServerSetValueInput;
import com.bytechef.ee.automation.app.web.graphql.AppDataTableGraphQlController.AppServerSetValueResponse;
import com.bytechef.ee.automation.app.web.graphql.AppDraftGraphQlController.AppApiCollectionNeed;
import com.bytechef.ee.automation.app.web.graphql.AppDraftGraphQlController.AppConnectionNeed;
import com.bytechef.ee.automation.app.web.graphql.AppDraftGraphQlController.AppDataTableNeedColumn;
import com.bytechef.ee.automation.app.web.graphql.AppDraftGraphQlController.AppDataTableNeedInput;
import com.bytechef.ee.automation.app.web.graphql.AppDraftGraphQlController.AppDataTableNeedResponse;
import com.bytechef.ee.automation.app.web.graphql.AppDraftGraphQlController.AppDraftResponse;
import com.bytechef.ee.automation.app.web.graphql.AppDraftGraphQlController.AppNeedsInput;
import com.bytechef.ee.automation.app.web.graphql.AppDraftGraphQlController.AppNeedsResponse;
import com.bytechef.ee.automation.app.web.graphql.AppDraftGraphQlController.AppWorkflowNeed;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.data.table.domain.ColumnType;
import java.lang.reflect.Method;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppDraftGraphQlControllerTest {

    private static final AppApiCollectionNeed API_COLLECTION_NEED = new AppApiCollectionNeed(
        "billing", "Billing", List.of("GET /invoices"));
    private static final long APP_ID = 5L;
    private static final List<AppDataTableNeedColumn> COLUMNS = List.of(
        new AppDataTableNeedColumn("item", ColumnType.STRING), new AppDataTableNeedColumn("status", ColumnType.STRING));
    private static final AppConnectionNeed CONNECTION_NEED = new AppConnectionNeed(
        "chat", "slack", 1, List.of("sendMessage"), List.of("search"), true, List.of("GET"));
    private static final UUID PROJECT_UUID = UUID.fromString("5c1d2f60-9a53-4c5e-8a41-3f7b8e2d0001");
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
        Map.of("billing", new ApiCollectionNeed("Billing", List.of("GET /invoices"))));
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
                    List.of(new AppServerSetValueResponse("status", AppServerSetValueType.CONSTANT, "Waiting")))),
            List.of(CONNECTION_NEED), List.of(API_COLLECTION_NEED));

        assertThat(controller.appDraft(APP_ID)).isEqualTo(
            new AppDraftResponse(
                APP_ID, AppKind.STANDALONE, false, "2026-01-01T00:00:00Z", needsResponse, "needs-hash", false, null,
                "source-hash", false, "accepted-source-hash", "main", "commit", "release", "accepted-commit"));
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
                        List.of(new AppServerSetValueInput("status", AppServerSetValueType.CONSTANT, "Waiting")))),
                List.of(CONNECTION_NEED), List.of(API_COLLECTION_NEED)));

        verify(appDraftFacade).updateNeeds(APP_ID, NEEDS);
    }

    @Test
    void testUpdateAppNeedsRefusesAKeyListedTwice() {
        AppNeedsInput needs = new AppNeedsInput(
            List.of(), List.of(), List.of(CONNECTION_NEED, CONNECTION_NEED), List.of());

        assertThatThrownBy(() -> controller.updateAppNeeds(APP_ID, needs)).isInstanceOfSatisfying(
            ConfigurationException.class,
            configurationException -> assertThat(configurationException.getErrorKey())
                .isEqualTo(AppErrorType.APP_BINDING_KEY_ALREADY_EXISTS.getErrorKey()));

        verifyNoInteractions(appDraftFacade);
    }

    private static AppDraftDTO newAppDraft() {
        return new AppDraftDTO(
            APP_ID, AppKind.STANDALONE, false, Instant.parse("2026-01-01T00:00:00Z"), NEEDS, "needs-hash", false, null,
            "source-hash", false, "accepted-source-hash", false, "main", "commit", "release", "accepted-commit");
    }
}
