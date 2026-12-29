/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.migration;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.platform.ai.skill.migration.WorkflowAiSkillVersionBackfillMigrator;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.util.ClassUtils;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ActiveProfiles("testint")
@Import(PostgreSQLContainerConfiguration.class)
@SpringBootTest(classes = MigrationApplication.class)
class MigrationApplicationIntTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void testChangelogsOfEveryModuleRun() {
        List<String> filenames = jdbcTemplate.queryForList("SELECT filename FROM databasechangelog", String.class);

        assertThat(filenames).anyMatch(filename -> filename.contains("platform/user/"));
        assertThat(filenames).anyMatch(filename -> filename.contains("atlas/execution/"));
        assertThat(filenames).anyMatch(filename -> filename.contains("automation/configuration/"));
    }

    @Test
    void testSkillVersionBackfillRuns() {
        Integer count = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM databasechangelog WHERE id = '20261230000002-1' AND exectype = 'EXECUTED'",
            Integer.class);

        assertThat(count).isEqualTo(1);
    }

    @Test
    void testSkillVersionBackfillReadsTriggersAndANestedSkill() {
        jdbcTemplate.update(
            "INSERT INTO workspace (id, name, created_date, created_by, last_modified_date, last_modified_by, " +
                "version) VALUES (5001, 'backfill', now(), 'system', now(), 'system', 0)");
        jdbcTemplate.update(
            "INSERT INTO project (id, name, workspace_id, uuid, created_date, created_by, last_modified_date, " +
                "last_modified_by, version) VALUES (5001, 'backfill', 5001, gen_random_uuid(), now(), 'system', " +
                "now(), 'system', 0)");
        jdbcTemplate.update("INSERT INTO project_version (project_id, version, status) VALUES (5001, 1, 1)");
        jdbcTemplate.update(
            "INSERT INTO workflow (id, definition, format, created_date, created_by, last_modified_date, " +
                "last_modified_by, version) VALUES ('backfill-workflow', ?, 0, now(), 'system', now(), 'system', 0)",
            """
                {
                    "triggers": [{"name": "trigger_1", "type": "manual/v1/manual"}],
                    "tasks": [{
                        "name": "aiAgent_1",
                        "type": "aiAgent/v1/chat",
                        "clusterElements": {"tools": [{
                            "name": "skillsTool_1",
                            "type": "aiAgentUtils/v1/skillsTool",
                            "parameters": {"skills": [5001]}
                        }]}
                    }]
                }
                """);
        jdbcTemplate.update(
            "INSERT INTO project_workflow (project_id, project_version, workflow_id, uuid, created_date, " +
                "created_by, last_modified_date, last_modified_by, version) VALUES (5001, 1, 'backfill-workflow', " +
                "gen_random_uuid(), now(), 'system', now(), 'system', 0)");
        jdbcTemplate.update(
            "INSERT INTO ai_skill (id, name, skill_file, created_date, created_by, last_modified_date, " +
                "last_modified_by, version) VALUES (5001, 'backfill', 'file', now(), 'system', now(), 'system', 0)");
        jdbcTemplate.update(
            "INSERT INTO ai_skill_version (id, ai_skill_id, version, name, skill_file, created_date, created_by) " +
                "VALUES (5001, 5001, 1, 'backfill', 'file', now(), 'system')");

        WorkflowAiSkillVersionBackfillMigrator workflowAiSkillVersionBackfillMigrator =
            new WorkflowAiSkillVersionBackfillMigrator(jdbcTemplate);

        workflowAiSkillVersionBackfillMigrator.migrate(null);

        List<Long> aiSkillVersionIds = jdbcTemplate.queryForList(
            "SELECT ai_skill_version_id FROM workflow_ai_skill_version WHERE workflow_id = 'backfill-workflow'",
            Long.class);

        assertThat(aiSkillVersionIds).containsExactly(5001L);
    }

    @Test
    void testMonoOnlyChangesetRuns() {
        Integer count = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM information_schema.tables WHERE table_name = 'api_key'", Integer.class);

        assertThat(count).isEqualTo(1);
    }

    @Test
    void testNoWebServerOnClasspath() {
        assertThat(ClassUtils.isPresent("org.springframework.boot.web.server.WebServer", null)).isFalse();
    }
}
