/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.apiplatform.configuration.tool;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.repository.ProjectDeploymentRepository;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.ee.automation.apiplatform.configuration.dto.ApiCollectionDTO;
import com.bytechef.ee.automation.apiplatform.configuration.facade.ApiCollectionFacade;
import com.bytechef.ee.automation.apiplatform.configuration.repository.ApiCollectionRepository;
import com.bytechef.ee.automation.apiplatform.configuration.tool.config.ApiCollectionToolIntTestConfiguration;
import com.bytechef.ee.automation.apiplatform.configuration.tool.config.ApiCollectionToolIntTestSharedMocks;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ApiCollectionToolIntTestSharedMocks
@ExtendWith(ObjectMapperSetupExtension.class)
@Import(PostgreSQLContainerConfiguration.class)
@SpringBootTest(classes = ApiCollectionToolIntTestConfiguration.class, properties = "bytechef.edition=ee")
abstract class AbstractApiCollectionToolIntTest {

    protected static final long OTHER_WORKSPACE_ID = 9302;
    protected static final long WORKSPACE_ID = 9301;

    protected final JsonMapper jsonMapper = new JsonMapper();

    @Autowired
    protected ApiCollectionFacade apiCollectionFacade;

    @Autowired
    protected ApiCollectionRepository apiCollectionRepository;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private ProjectDeploymentRepository projectDeploymentRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @BeforeEach
    void beforeEachApiCollectionToolIntTest() {
        for (long workspaceId : List.of(WORKSPACE_ID, OTHER_WORKSPACE_ID)) {
            deleteWorkspace(workspaceId);

            JdbcClient.StatementSpec statementSpec = jdbcClient.sql(
                "INSERT INTO workspace " +
                    "(id, name, created_date, created_by, last_modified_date, last_modified_by, version) " +
                    "VALUES (?, ?, CURRENT_TIMESTAMP, 'test', CURRENT_TIMESTAMP, 'test', 0)");

            statementSpec = statementSpec.params(workspaceId, "api-collection-tool-workspace-" + workspaceId);

            statementSpec.update();
        }
    }

    @AfterEach
    void afterEachApiCollectionToolIntTest() {
        SecurityContextHolder.clearContext();

        apiCollectionRepository.deleteAll();
        projectDeploymentRepository.deleteAll();
        projectRepository.deleteAll();

        for (long workspaceId : List.of(WORKSPACE_ID, OTHER_WORKSPACE_ID)) {
            deleteWorkspace(workspaceId);
        }
    }

    protected ApiCollectionDTO createApiCollection(long projectId, Environment environment, String name) {
        return apiCollectionFacade.createApiCollection(
            new ApiCollectionDTO(
                1, name, null, null, null, false, List.of(), environment, null, null, null, name, null, projectId,
                null, 0, 1, List.of(), 0, null));
    }

    protected Project createPublishedProject(long workspaceId) {
        Project project = Project.builder()
            .name("api-collection-tool-project-" + workspaceId)
            .workspaceId(workspaceId)
            .build();

        project.publish("v1");

        return projectRepository.save(project);
    }

    private void deleteWorkspace(long workspaceId) {
        JdbcClient.StatementSpec statementSpec = jdbcClient.sql("DELETE FROM workspace WHERE id = ?");

        statementSpec = statementSpec.param(workspaceId);

        statementSpec.update();
    }
}
