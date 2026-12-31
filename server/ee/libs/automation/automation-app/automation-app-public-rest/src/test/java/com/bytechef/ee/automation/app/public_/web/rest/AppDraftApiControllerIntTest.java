/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.public_.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.dto.AppCommitDTO;
import com.bytechef.ee.automation.app.dto.AppDraftDTO;
import com.bytechef.ee.automation.app.dto.AppNeedsUpdateDTO;
import com.bytechef.ee.automation.app.facade.AppDraftFacade;
import com.bytechef.ee.automation.app.facade.AppDraftFacade.NeedsAcceptance;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ApiCollectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ConnectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.needs.AppServerSetValueType;
import com.bytechef.jackson.config.JacksonConfiguration;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.data.table.domain.ColumnType;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Answers;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(
    classes = {
        JacksonConfiguration.class, AppDraftApiController.class, EnvironmentModelConverter.class
    })
@TestPropertySource(properties = "bytechef.edition=ee")
@WebMvcTest(AppDraftApiController.class)
@WithMockUser
class AppDraftApiControllerIntTest {

    private static final String PROJECT_UUID = "6f1d3c1e-58a4-4c1f-9a4d-1f1c2d3e4f50";

    private static final String NEEDS_BODY = """
        {
          "needs": {
            "workflows": {
              "lookup": {"projectUuid": "PROJECT_UUID", "workflowUuid": "wf-1"}
            },
            "tables": {
              "orders": {
                "tableName": "orders",
                "columns": {"total": "number", "owner": "STRING"},
                "operations": ["READ", "CREATE"],
                "ownerColumn": "owner",
                "writableColumns": ["total"],
                "serverSetValues": {"owner": {"type": "CALLER_ID"}}
              }
            },
            "connections": {
              "crm": {"componentName": "hubspot", "connectionVersion": 1, "actionNames": ["getContact"]}
            },
            "apiCollections": {}
          },
          "accept": ACCEPT
        }
        """;

    private static final String LINKS = """
        "columns": {"customer": "link", "product": "LINK"},
        "links": {
          "product": {"tableName": "products", "columns": {"title": "STRING"}, "labelColumn": "title"},
          "customer": {"tableName": "customers", "columns": {"name": "string"}, "labelColumn": "name"}
        }
        """;

    @MockitoBean
    private AppDraftFacade appDraftFacade;

    @MockitoBean(answers = Answers.CALLS_REAL_METHODS)
    private EnvironmentService environmentService;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testGetAppDraftReturnsTheNeedsAndTheCommit() throws Exception {
        when(appDraftFacade.getDraft(1L)).thenReturn(draftDto());

        mockMvc.perform(get("/v1/apps/1/draft").header("X-Environment", "DEVELOPMENT"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.appId").value(1))
            .andExpect(jsonPath("$.keptAgents").value(nullValue()))
            .andExpect(jsonPath("$.kind").value("STANDALONE"))
            .andExpect(jsonPath("$.needsAccepted").value(true))
            .andExpect(jsonPath("$.needs.connections.crm.componentName").value("hubspot"))
            .andExpect(jsonPath("$.needs.tables.orders.columns.total").value("NUMBER"))
            .andExpect(jsonPath("$.needs.workflows.lookup.projectUuid").value(PROJECT_UUID))
            .andExpect(jsonPath("$.gitCommitSha").value("abc123"))
            .andExpect(jsonPath("$.needsSha256").value("needs-hash"))
            .andExpect(jsonPath("$.acceptedNeedsSha256").value("accepted-needs-hash"))
            .andExpect(jsonPath("$.sourceSha256").value("source-hash"))
            .andExpect(jsonPath("$.acceptedSourceSha256").value("accepted-source-hash"));
    }

    @Test
    void testUpdateAppNeedsWithAcceptAcceptsTheNeeds() throws Exception {
        when(appDraftFacade.updateNeeds(eq(1L), any(), any(), anyBoolean())).thenReturn(updateDto(draftDto()));

        mockMvc
            .perform(
                put("/v1/apps/1/draft/needs").header("X-Environment", "DEVELOPMENT")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(needsBody(true)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.appId").value(1));

        ArgumentCaptor<AppNeeds> needsCaptor = ArgumentCaptor.forClass(AppNeeds.class);

        verify(appDraftFacade).updateNeeds(eq(1L), needsCaptor.capture(), eq(NeedsAcceptance.ACCEPT), eq(true));

        AppNeeds needs = needsCaptor.getValue();

        assertThat(needs.connections())
            .containsEntry("crm", new ConnectionNeed("hubspot", 1, List.of("getContact"), List.of(), false, List.of()));
        assertThat(needs.workflows())
            .containsEntry("lookup", new WorkflowNeed(UUID.fromString(PROJECT_UUID), "wf-1", null, null));

        TableNeed tableNeed = needs.tables()
            .get("orders");

        assertThat(tableNeed.columns())
            .containsEntry("total", ColumnType.NUMBER)
            .containsEntry("owner", ColumnType.STRING);
        assertThat(tableNeed.operations())
            .containsExactlyInAnyOrder(AppDataTableOperation.READ, AppDataTableOperation.CREATE);
        assertThat(
            tableNeed.serverSetValues()
                .get("owner")
                .type())
                    .isEqualTo(AppServerSetValueType.CALLER_ID);
    }

    @Test
    void testUpdateAppNeedsWithoutAcceptLeavesThemUnaccepted() throws Exception {
        when(appDraftFacade.updateNeeds(eq(1L), any(), any(), anyBoolean())).thenReturn(updateDto(draftDto()));

        mockMvc
            .perform(
                put("/v1/apps/1/draft/needs").header("X-Environment", "DEVELOPMENT")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(needsBody(false)))
            .andExpect(status().isOk());

        verify(appDraftFacade).updateNeeds(eq(1L), any(), eq(NeedsAcceptance.LEAVE_UNACCEPTED), eq(true));
    }

    @ParameterizedTest(name = "{0} becomes {1}")
    @CsvSource(delimiter = '|', value = {
        "\"total\": \"number\" | \"total\": \"money\"", "\"total\": \"number\" | \"total\": null",
        "\"PROJECT_UUID\" | \"not-a-uuid\"", "[\"getContact\"] | [null]",
        "{\"type\": \"CALLER_ID\"} | null", "\"apiCollections\": {} | \"apiCollections\": {\"orders\": null}",
        "\"apiCollections\": {} | \"agents\": {\"helper\": null}",
        "\"apiCollections\": {} | \"agents\": {\"helper\": {\"projectUuid\": \"x\", \"workflowUuid\": \"a\"}}"
    })
    void testUpdateAppNeedsThatAreNotValidIs400(String valid, String invalid) throws Exception {
        mockMvc
            .perform(
                put("/v1/apps/1/draft/needs").header("X-Environment", "DEVELOPMENT")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(needsBody(true, valid, invalid)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("APP_NEEDS_INVALID"));

        verifyNoInteractions(appDraftFacade);
    }

    @Test
    void testUpdateAppNeedsKeepsAFileColumn() throws Exception {
        TableNeed fileNeed = new TableNeed(
            "orders", Map.of("photo", ColumnType.FILE), Set.of(AppDataTableOperation.READ), null, List.of(), Map.of());

        AppNeeds needs = new AppNeeds(Map.of(), Map.of("orders", fileNeed), Map.of(), Map.of());

        when(appDraftFacade.updateNeeds(1L, needs, NeedsAcceptance.LEAVE_UNACCEPTED, true))
            .thenReturn(updateDto(draftDto(needs)));

        mockMvc
            .perform(
                put("/v1/apps/1/draft/needs").header("X-Environment", "DEVELOPMENT")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                            {"needs": {"tables": {"orders": {"tableName": "orders", "columns": {"photo": "file"},
                              "operations": ["READ"]}}}}
                            """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.needs.tables.orders.columns.photo").value("FILE"));
    }

    @Test
    void testUpdateAppNeedsKeepsTheLinks() throws Exception {
        when(appDraftFacade.updateNeeds(eq(1L), any(), any(), anyBoolean())).thenReturn(updateDto(draftDto()));

        mockMvc
            .perform(
                put("/v1/apps/1/draft/needs").header("X-Environment", "DEVELOPMENT")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(linkedNeedsBody("", "")))
            .andExpect(status().isOk());

        TableNeed expectedNeed = linkedNeed();

        verify(appDraftFacade).updateNeeds(
            1L, new AppNeeds(Map.of(), Map.of("orders", expectedNeed), Map.of(), Map.of()),
            NeedsAcceptance.LEAVE_UNACCEPTED, true);
    }

    @ParameterizedTest(name = "{2}")
    @CsvSource(delimiter = '|', textBlock = """
        "name": "string" | "name": null    | The link column 'customer' lists 'name' without a type
        "name": "string" | "name": "money" | The link column 'customer' lists 'name' with the unknown type 'money'
        "customer": {"tableName": "customers", "columns": {"name": "string"}, "labelColumn": "name"} \
        | "customer": null | The link column 'customer' of table 'orders' has an empty entry in links
        """)
    void testUpdateAppNeedsWithALinkThatIsNotValidIs400(String valid, String invalid, String message)
        throws Exception {

        mockMvc
            .perform(
                put("/v1/apps/1/draft/needs").header("X-Environment", "DEVELOPMENT")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(linkedNeedsBody(valid, invalid)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("APP_NEEDS_INVALID"))
            .andExpect(jsonPath("$.message").value(message));

        verifyNoInteractions(appDraftFacade);
    }

    @Test
    void testGetAppDraftReturnsTheLinks() throws Exception {
        AppNeeds needs = new AppNeeds(Map.of(), Map.of("orders", linkedNeed()), Map.of(), Map.of());

        when(appDraftFacade.getDraft(1L)).thenReturn(draftDto(needs));

        mockMvc.perform(get("/v1/apps/1/draft").header("X-Environment", "DEVELOPMENT"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.needs.tables.orders.links.customer.tableName").value("customers"))
            .andExpect(jsonPath("$.needs.tables.orders.links.customer.columns.name").value("STRING"))
            .andExpect(jsonPath("$.needs.tables.orders.links.customer.labelColumn").value("name"))
            .andExpect(jsonPath("$.needs.tables.orders.links.product.tableName").value("products"));
    }

    @Test
    void testGetAppDraftOfANeedWithoutLinksHasEmptyLinks() throws Exception {
        when(appDraftFacade.getDraft(1L)).thenReturn(draftDto());

        mockMvc.perform(get("/v1/apps/1/draft").header("X-Environment", "DEVELOPMENT"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.needs.tables.orders.tableName").value("orders"))
            .andExpect(jsonPath("$.needs.tables.orders.links").value(new LinkedHashMap<>()));
    }

    @Test
    void testUpdateAppNeedsReadsNullListsAsEmpty() throws Exception {
        when(appDraftFacade.updateNeeds(eq(1L), any(), any(), anyBoolean())).thenReturn(updateDto(draftDto()));

        String connections = """
            {"connections": {"crm": {"componentName": "hubspot", "connectionVersion": 1, "actionNames": null,
              "toolNames": null, "proxyAllowedMethods": null}},
             "apiCollections": {"orders": {"name": "Orders", "endpoints": null}},
             "tables": {"orders": {"tableName": "orders", "columns": {}, "operations": [], "writableColumns": null,
              "serverSetValues": null}}, "workflows": null}
            """;

        mockMvc
            .perform(
                put("/v1/apps/1/draft/needs").header("X-Environment", "DEVELOPMENT")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"needs\": " + connections + "}"))
            .andExpect(status().isOk());

        AppNeeds expectedNeeds = new AppNeeds(
            Map.of(), Map.of("orders", new TableNeed("orders", Map.of(), Set.of(), null, List.of(), Map.of())),
            Map.of("crm", new ConnectionNeed("hubspot", 1, List.of(), List.of(), false, List.of())),
            Map.of("orders", new ApiCollectionNeed("Orders", List.of())));

        verify(appDraftFacade).updateNeeds(1L, expectedNeeds, NeedsAcceptance.LEAVE_UNACCEPTED, true);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {
        "{}", "{\"agents\": null}"
    })
    void testNeedsThatDoNotMentionAgentsKeepThem(String needs) throws Exception {
        AppNeedsUpdateDTO appNeedsUpdate = new AppNeedsUpdateDTO(
            draftDto(agentNeeds("Order helper")), List.of("helper"));

        when(appDraftFacade.updateNeeds(1L, AppNeeds.empty(), NeedsAcceptance.LEAVE_UNACCEPTED, true))
            .thenReturn(appNeedsUpdate);

        updateNeeds(needs)
            .andExpect(jsonPath("$.keptAgents.length()").value(1))
            .andExpect(jsonPath("$.keptAgents[0]").value("helper"))
            .andExpect(jsonPath("$.needs.agents.helper.projectUuid").value(PROJECT_UUID))
            .andExpect(jsonPath("$.needs.agents.helper.workflowUuid").value("agent-1"))
            .andExpect(jsonPath("$.needs.agents.helper.label").value("Order helper"));
    }

    @Test
    void testEmptyAgentsRemoveThem() throws Exception {
        when(appDraftFacade.updateNeeds(1L, AppNeeds.empty(), NeedsAcceptance.LEAVE_UNACCEPTED, false))
            .thenReturn(updateDto(draftDto(AppNeeds.empty())));

        updateNeeds("{\"agents\": {}}")
            .andExpect(jsonPath("$.keptAgents.length()").value(0))
            .andExpect(jsonPath("$.needs.agents").doesNotHaveJsonPath());
    }

    @Test
    void testNeedsWithAgentsReplaceThem() throws Exception {
        when(appDraftFacade.updateNeeds(1L, agentNeeds(null), NeedsAcceptance.LEAVE_UNACCEPTED, false))
            .thenReturn(updateDto(draftDto(agentNeeds("Order helper"))));

        updateNeeds("""
            {"agents": {"helper": {"projectUuid": "%s", "workflowUuid": "agent-1", "label": "ignored"}}} \
            """.formatted(PROJECT_UUID))
            .andExpect(jsonPath("$.keptAgents.length()").value(0))
            .andExpect(jsonPath("$.needs.agents.helper.label").value("Order helper"));
    }

    @Test
    void testSetAppCommitPassesTheRefAndTheSha() throws Exception {
        when(appDraftFacade.setCommit(1L, "main", "abc123")).thenReturn(new AppCommitDTO("main", "abc123", true));

        mockMvc
            .perform(
                put("/v1/apps/1/draft/commit").header("X-Environment", "DEVELOPMENT")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"gitRef\":\"main\",\"gitCommitSha\":\"abc123\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.gitRef").value("main"))
            .andExpect(jsonPath("$.gitCommitSha").value("abc123"))
            .andExpect(jsonPath("$.needsAccepted").value(true));
    }

    @Test
    void testSetAppCommitWithoutAShaIs400() throws Exception {
        mockMvc
            .perform(
                put("/v1/apps/1/draft/commit").header("X-Environment", "DEVELOPMENT")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"gitRef\":\"main\"}"))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(appDraftFacade);
    }

    @ParameterizedTest(name = "X-Environment {0}")
    @ValueSource(strings = {
        "STAGING", "PRODUCTION"
    })
    void testDraftRoutesOutsideDevelopmentAre403(String requestEnvironment) throws Exception {
        mockMvc.perform(get("/v1/apps/1/draft").header("X-Environment", requestEnvironment))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("APP_OPERATION_DEVELOPMENT_ONLY"));
        mockMvc
            .perform(
                put("/v1/apps/1/draft/commit").header("X-Environment", requestEnvironment)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"gitCommitSha\":\"abc123\"}"))
            .andExpect(status().isForbidden());

        verifyNoInteractions(appDraftFacade);
    }

    private ResultActions updateNeeds(String needs) throws Exception {
        return mockMvc
            .perform(
                put("/v1/apps/1/draft/needs").header("X-Environment", "DEVELOPMENT")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"needs\": " + needs + "}"))
            .andExpect(status().isOk());
    }

    private static AppNeeds agentNeeds(String label) {
        return new AppNeeds(
            Map.of(), Map.of(), Map.of(), Map.of(),
            Map.of("helper", new AgentNeed(UUID.fromString(PROJECT_UUID), "agent-1", label)));
    }

    private static AppNeedsUpdateDTO updateDto(AppDraftDTO appDraft) {
        return new AppNeedsUpdateDTO(appDraft, List.of());
    }

    private static String needsBody(boolean accept) {
        return needsBody(accept, "", "");
    }

    private static String needsBody(boolean accept, String valid, String invalid) {
        String body = NEEDS_BODY.replace(valid, invalid)
            .replace("PROJECT_UUID", PROJECT_UUID);

        return body.replace("ACCEPT", String.valueOf(accept));
    }

    private static TableNeed linkedNeed() {
        return new TableNeed(
            "orders", Map.of("customer", ColumnType.LINK, "product", ColumnType.LINK), Set.of(), null, List.of(),
            Map.of(),
            Map.of(
                "customer", new LinkNeed("customers", Map.of("name", ColumnType.STRING), "name"),
                "product", new LinkNeed("products", Map.of("title", ColumnType.STRING), "title")));
    }

    private static String linkedNeedsBody(String valid, String invalid) {
        return "{\"needs\": {\"tables\": {\"orders\": {\"tableName\": \"orders\", " + LINKS.replace(valid, invalid) +
            "}}}}";
    }

    private static AppDraftDTO draftDto(AppNeeds needs) {
        return new AppDraftDTO(
            1L, AppKind.STANDALONE, false, null, needs, "needs-hash", "full-needs-hash", false, null, null,
            "accepted-needs-hash", null, false,
            null, false, null, null, null, null);
    }

    private static AppDraftDTO draftDto() {
        AppNeeds needs = new AppNeeds(
            Map.of("lookup", new WorkflowNeed(UUID.fromString(PROJECT_UUID), "wf-1", null, null)),
            Map.of(
                "orders",
                new TableNeed(
                    "orders", Map.of("total", ColumnType.NUMBER), Set.of(AppDataTableOperation.READ), null,
                    List.of(), Map.of())),
            Map.of("crm", new ConnectionNeed("hubspot", 1, List.of("getContact"), List.of(), false, List.of())),
            Map.of());

        return new AppDraftDTO(
            1L, AppKind.STANDALONE, true, null, needs, "needs-hash", "full-needs-hash", true, null, needs,
            "accepted-needs-hash", "source-hash",
            false,
            "accepted-source-hash", false, "main",
            "abc123", "main", "abc123");
    }
}
