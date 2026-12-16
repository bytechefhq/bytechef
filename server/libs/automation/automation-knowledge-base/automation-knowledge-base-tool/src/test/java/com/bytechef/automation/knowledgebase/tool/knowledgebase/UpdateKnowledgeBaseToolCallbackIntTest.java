/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.automation.knowledgebase.tool.knowledgebase;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.automation.knowledgebase.facade.WorkspaceKnowledgeBaseFacade;
import com.bytechef.automation.knowledgebase.repository.WorkspaceKnowledgeBaseRepository;
import com.bytechef.automation.knowledgebase.tool.config.KnowledgeBaseToolIntTestConfiguration;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBase;
import com.bytechef.platform.knowledgebase.repository.KnowledgeBaseRepository;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@Import(PostgreSQLContainerConfiguration.class)
@SpringBootTest(classes = KnowledgeBaseToolIntTestConfiguration.class)
class UpdateKnowledgeBaseToolCallbackIntTest {

    private static final long ENVIRONMENT_ID = 0;
    private static final long OTHER_ENVIRONMENT_ID = 1;
    private static final long OTHER_WORKSPACE_ID = 9302;
    private static final long WORKSPACE_ID = 9301;

    private final JsonMapper jsonMapper = new JsonMapper();

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private KnowledgeBaseRepository knowledgeBaseRepository;

    @Autowired
    private WorkspaceKnowledgeBaseFacade workspaceKnowledgeBaseFacade;

    @Autowired
    private WorkspaceKnowledgeBaseRepository workspaceKnowledgeBaseRepository;

    @BeforeEach
    void beforeEach() {
        deleteKnowledgeBasesAndWorkspaces();

        for (long workspaceId : List.of(WORKSPACE_ID, OTHER_WORKSPACE_ID)) {
            jdbcTemplate.update(
                "INSERT INTO workspace " +
                    "(id, name, created_date, created_by, last_modified_date, last_modified_by, version) " +
                    "VALUES (?, ?, CURRENT_TIMESTAMP, 'test', CURRENT_TIMESTAMP, 'test', 0)",
                workspaceId, "knowledge-base-tool-workspace-" + workspaceId);
        }
    }

    @AfterEach
    void afterEach() {
        deleteKnowledgeBasesAndWorkspaces();
    }

    @Test
    void testRenamesAndKeepsEveryOtherField() {
        long knowledgeBaseId = createKnowledgeBase(WORKSPACE_ID, ENVIRONMENT_ID);

        JsonNode resultNode = callTool(
            """
                {"knowledgeBaseId": %d, "name": "Help center"}""".formatted(knowledgeBaseId),
            toolContext(WORKSPACE_ID, ENVIRONMENT_ID));

        assertThat(resultNode.get("updated")
            .asBoolean()).isTrue();
        assertThat(resultNode.get("name")
            .asString()).isEqualTo("Help center");

        KnowledgeBase knowledgeBase = workspaceKnowledgeBaseFacade.getKnowledgeBase(knowledgeBaseId);

        assertThat(knowledgeBase.getName()).isEqualTo("Help center");
        assertThat(knowledgeBase.getDescription()).isEqualTo("Answers for customers");
        assertThat(knowledgeBase.getMaxChunkSize()).isEqualTo(512);
        assertThat(knowledgeBase.getMinChunkSizeChars()).isEqualTo(50);
        assertThat(knowledgeBase.getOverlap()).isEqualTo(64);
    }

    @Test
    void testUpdatesTheDescriptionAndKeepsTheName() {
        long knowledgeBaseId = createKnowledgeBase(WORKSPACE_ID, ENVIRONMENT_ID);

        callTool(
            """
                {"knowledgeBaseId": %d, "description": "Internal runbooks"}""".formatted(knowledgeBaseId),
            toolContext(WORKSPACE_ID, ENVIRONMENT_ID));

        KnowledgeBase knowledgeBase = workspaceKnowledgeBaseFacade.getKnowledgeBase(knowledgeBaseId);

        assertThat(knowledgeBase.getName()).isEqualTo("Support articles");
        assertThat(knowledgeBase.getDescription()).isEqualTo("Internal runbooks");
        assertThat(knowledgeBase.getMaxChunkSize()).isEqualTo(512);
    }

    @Test
    void testRefusesKnowledgeBaseOwnedByAnotherWorkspace() {
        long knowledgeBaseId = createKnowledgeBase(OTHER_WORKSPACE_ID, ENVIRONMENT_ID);

        JsonNode resultNode = callTool(
            """
                {"knowledgeBaseId": %d, "name": "Help center"}""".formatted(knowledgeBaseId),
            toolContext(WORKSPACE_ID, ENVIRONMENT_ID));

        JsonNode errorNode = resultNode.get("error");

        assertThat(errorNode.asString())
            .isEqualTo("Knowledge base " + knowledgeBaseId + " not found in the current workspace.");
        assertNameIsUnchanged(knowledgeBaseId);
    }

    @Test
    void testRequiresANameOrADescription() {
        long knowledgeBaseId = createKnowledgeBase(WORKSPACE_ID, ENVIRONMENT_ID);

        JsonNode resultNode = callTool(
            """
                {"knowledgeBaseId": %d}""".formatted(knowledgeBaseId),
            toolContext(WORKSPACE_ID, ENVIRONMENT_ID));

        JsonNode errorNode = resultNode.get("error");

        assertThat(errorNode.asString()).isEqualTo("Supply at least one of name or description");
    }

    @Test
    void testRequiresTheKnowledgeBaseId() {
        JsonNode resultNode = callTool("{\"name\": \"Help center\"}", toolContext(WORKSPACE_ID, ENVIRONMENT_ID));

        JsonNode errorNode = resultNode.get("error");

        assertThat(errorNode.asString()).isEqualTo("knowledgeBaseId is required");
    }

    @Test
    void testRequiresTheWorkspaceContext() {
        long knowledgeBaseId = createKnowledgeBase(WORKSPACE_ID, ENVIRONMENT_ID);

        JsonNode resultNode = callTool(
            """
                {"knowledgeBaseId": %d, "name": "Help center"}""".formatted(knowledgeBaseId),
            null);

        JsonNode errorNode = resultNode.get("error");

        assertThat(errorNode.asString())
            .isEqualTo("Workspace context unavailable - open this chat from the AI Hub of a workspace.");
        assertNameIsUnchanged(knowledgeBaseId);
    }

    @Test
    void testFallsBackToTheDefaultEnvironmentWithoutAnEnvironmentContext() {
        long knowledgeBaseId = createKnowledgeBase(WORKSPACE_ID, ENVIRONMENT_ID);
        long otherEnvironmentKnowledgeBaseId = createKnowledgeBase(WORKSPACE_ID, OTHER_ENVIRONMENT_ID);

        JsonNode resultNode = callTool(
            """
                {"knowledgeBaseId": %d, "name": "Help center"}""".formatted(knowledgeBaseId),
            toolContext(WORKSPACE_ID, null));

        assertThat(resultNode.get("name")
            .asString()).isEqualTo("Help center");

        JsonNode otherEnvironmentResultNode = callTool(
            """
                {"knowledgeBaseId": %d, "name": "Help center"}""".formatted(otherEnvironmentKnowledgeBaseId),
            toolContext(WORKSPACE_ID, null));

        JsonNode errorNode = otherEnvironmentResultNode.get("error");

        assertThat(errorNode.asString())
            .isEqualTo("Knowledge base " + otherEnvironmentKnowledgeBaseId + " not found in the current workspace.");
    }

    private void assertNameIsUnchanged(long knowledgeBaseId) {
        KnowledgeBase knowledgeBase = workspaceKnowledgeBaseFacade.getKnowledgeBase(knowledgeBaseId);

        assertThat(knowledgeBase.getName()).isEqualTo("Support articles");
    }

    private JsonNode callTool(String toolInput, ToolContext toolContext) {
        UpdateKnowledgeBaseToolCallback toolCallback = new UpdateKnowledgeBaseToolCallback(
            workspaceKnowledgeBaseFacade);

        return jsonMapper.readTree(toolCallback.call(toolInput, toolContext));
    }

    private long createKnowledgeBase(long workspaceId, long environmentId) {
        KnowledgeBase knowledgeBase = new KnowledgeBase();

        knowledgeBase.setName("Support articles");
        knowledgeBase.setDescription("Answers for customers");
        knowledgeBase.setMaxChunkSize(512);
        knowledgeBase.setMinChunkSizeChars(50);
        knowledgeBase.setOverlap(64);

        KnowledgeBase createdKnowledgeBase = workspaceKnowledgeBaseFacade.createWorkspaceKnowledgeBase(
            knowledgeBase, workspaceId, environmentId);

        return createdKnowledgeBase.getId();
    }

    private void deleteKnowledgeBasesAndWorkspaces() {
        workspaceKnowledgeBaseRepository.deleteAll();
        knowledgeBaseRepository.deleteAll();

        for (long workspaceId : List.of(WORKSPACE_ID, OTHER_WORKSPACE_ID)) {
            jdbcTemplate.update("DELETE FROM workspace WHERE id = ?", workspaceId);
        }
    }

    private static ToolContext toolContext(Long workspaceId, Long environmentId) {
        AgentToolInvocationContext invocationContext = AgentToolInvocationContext.builder()
            .workspaceId(workspaceId)
            .environmentId(environmentId)
            .build();

        return new ToolContext(invocationContext.toToolContext());
    }
}
