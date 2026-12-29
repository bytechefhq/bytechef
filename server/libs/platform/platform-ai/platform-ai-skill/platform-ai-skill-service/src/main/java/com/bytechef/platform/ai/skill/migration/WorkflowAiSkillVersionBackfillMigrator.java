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

package com.bytechef.platform.ai.skill.migration;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.platform.ai.skill.domain.AiSkillReference;
import com.bytechef.platform.ai.skill.util.AiSkillReferenceCollector;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * @author Ivica Cardic
 */
public class WorkflowAiSkillVersionBackfillMigrator {

    private static final Logger log = LoggerFactory.getLogger(WorkflowAiSkillVersionBackfillMigrator.class);

    private static final int FIRST_VERSION = 1;
    private static final int PUBLISHED_STATUS = 1;
    private static final int UNPINNED_VERSION = 0;

    private final JdbcTemplate jdbcTemplate;

    @SuppressFBWarnings("EI")
    public WorkflowAiSkillVersionBackfillMigrator(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public MigrationResult migrate(@Nullable String schemaName) {
        String schema = resolveSchema(schemaName);

        int referenceCount = 0;
        int skippedCount = 0;
        int workflowCount = 0;

        for (String workflowId : getPublishedWorkflowIds(schema)) {
            WorkflowDefinition workflowDefinition = getWorkflowDefinition(schema, workflowId);

            Set<Long> aiSkillIds = readAiSkillIds(workflowId, workflowDefinition);

            if (aiSkillIds == null) {
                skippedCount++;

                continue;
            }

            int recordedCount = 0;

            for (Long aiSkillId : aiSkillIds) {
                recordedCount += recordFirstVersion(schema, workflowId, aiSkillId);
            }

            if (recordedCount > 0) {
                referenceCount += recordedCount;
                workflowCount++;
            }
        }

        log.info(
            "Recorded {} skill versions for {} published workflows and skipped {} unreadable workflows in schema {}",
            referenceCount, workflowCount, skippedCount, schema);

        return new MigrationResult(workflowCount, referenceCount, skippedCount);
    }

    private Set<String> getPublishedWorkflowIds(String schema) {
        Set<String> workflowIds = new TreeSet<>();

        if (tableExists(schema, "workflow")) {
            workflowIds.addAll(getPublishedWorkflowIds(schema, "project"));
            workflowIds.addAll(getPublishedWorkflowIds(schema, "integration"));
        }

        return workflowIds;
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private List<String> getPublishedWorkflowIds(String schema, String owner) {
        String versionTable = owner + "_version";
        String workflowTable = owner + "_workflow";

        if (!tableExists(schema, versionTable) || !tableExists(schema, workflowTable)) {
            return List.of();
        }

        String ownerIdColumn = owner + "_id";

        return jdbcTemplate.queryForList(
            "SELECT workflow.id FROM " + qualify(schema, "workflow") + " workflow JOIN " +
                qualify(schema, workflowTable) + " owner_workflow ON owner_workflow.workflow_id = workflow.id JOIN " +
                qualify(schema, versionTable) + " owner_version ON owner_version." + ownerIdColumn +
                " = owner_workflow." + ownerIdColumn + " AND owner_version.version = owner_workflow." + versionTable +
                " WHERE owner_version.status = ?",
            String.class, PUBLISHED_STATUS);
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private WorkflowDefinition getWorkflowDefinition(String schema, String workflowId) {
        return jdbcTemplate.queryForObject(
            "SELECT definition, format FROM " + qualify(schema, "workflow") + " WHERE id = ?",
            (resultSet, rowNumber) -> new WorkflowDefinition(
                resultSet.getString("definition"), resultSet.getInt("format")),
            workflowId);
    }

    private static @Nullable Set<Long> readAiSkillIds(String workflowId, WorkflowDefinition workflowDefinition) {
        Set<Long> aiSkillIds = new TreeSet<>();

        try {
            Workflow.Format format = Workflow.Format.values()[workflowDefinition.format()];

            for (AiSkillReference aiSkillReference : AiSkillReferenceCollector.collect(
                workflowDefinition.definition(), format)) {

                aiSkillIds.add(aiSkillReference.aiSkillId());
            }
        } catch (RuntimeException runtimeException) {
            log.warn(
                "Published workflow {} has a definition that cannot be read, so no skill versions were recorded for it",
                workflowId, runtimeException);

            return null;
        }

        return aiSkillIds;
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    private int recordFirstVersion(String schema, String workflowId, long aiSkillId) {
        String recordedVersionTable = qualify(schema, "workflow_ai_skill_version");

        return jdbcTemplate.update(
            "INSERT INTO " + recordedVersionTable +
                " (workflow_id, ai_skill_id, pinned_version, ai_skill_version_id) " +
                "SELECT CAST(? AS VARCHAR(256)), skill_version.ai_skill_id, " + UNPINNED_VERSION +
                ", skill_version.id FROM " + qualify(schema, "ai_skill_version") + " skill_version " +
                "WHERE skill_version.ai_skill_id = ? AND skill_version.version = ? AND NOT EXISTS (SELECT 1 FROM " +
                recordedVersionTable + " recorded_version WHERE recorded_version.workflow_id = ? " +
                "AND recorded_version.ai_skill_id = skill_version.ai_skill_id " +
                "AND recorded_version.pinned_version = " + UNPINNED_VERSION + ")",
            workflowId, aiSkillId, FIRST_VERSION, workflowId);
    }

    private String resolveSchema(@Nullable String schemaName) {
        if (schemaName != null && !schemaName.isBlank()) {
            return schemaName;
        }

        return jdbcTemplate.queryForObject("SELECT current_schema()", String.class);
    }

    private boolean tableExists(String schema, String tableName) {
        Integer count = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = ? AND LOWER(table_name) = ?",
            Integer.class, schema, tableName);

        return count != null && count > 0;
    }

    private static String qualify(String schema, String tableName) {
        return '"' + schema.replace("\"", "\"\"") + "\"." + tableName;
    }

    public record MigrationResult(int workflowCount, int referenceCount, int skippedCount) {
    }

    private record WorkflowDefinition(String definition, int format) {
    }
}
