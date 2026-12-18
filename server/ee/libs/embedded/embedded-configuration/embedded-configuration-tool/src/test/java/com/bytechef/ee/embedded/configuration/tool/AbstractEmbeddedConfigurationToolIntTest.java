/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.bytechef.ee.embedded.configuration.facade.AutomationProjectCodeWorkflowFacade;
import com.bytechef.ee.embedded.configuration.facade.AutomationProjectFacade;
import com.bytechef.ee.embedded.configuration.facade.IntegrationCodeWorkflowFacade;
import com.bytechef.ee.embedded.configuration.tool.config.EmbeddedConfigurationToolIntTestConfiguration;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@Import(PostgreSQLContainerConfiguration.class)
@SpringBootTest(classes = EmbeddedConfigurationToolIntTestConfiguration.class)
public abstract class AbstractEmbeddedConfigurationToolIntTest {

    @MockitoSpyBean
    protected AutomationProjectCodeWorkflowFacade automationProjectCodeWorkflowFacade;

    @MockitoSpyBean
    protected AutomationProjectFacade automationProjectFacade;

    @MockitoSpyBean
    protected IntegrationCodeWorkflowFacade integrationCodeWorkflowFacade;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @BeforeEach
    void beforeEachEmbeddedConfigurationToolIntTest() {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated(
                "admin@localhost.com", null, List.of(new SimpleGrantedAuthority(AuthorityConstants.ADMIN))));

        SecurityContextHolder.setContext(securityContext);
    }

    @AfterEach
    void afterEachEmbeddedConfigurationToolIntTest() {
        jdbcTemplate.execute("TRUNCATE TABLE integration, project, code_workflow_container, workflow CASCADE");

        SecurityContextHolder.clearContext();
    }

    protected static void assertReportsTheExceptionType(
        ExecutionException executionException, String failureMessage) {

        Throwable cause = executionException.getCause();

        Class<? extends Throwable> causeClass = cause.getClass();

        assertThat(executionException).hasMessage(failureMessage + ": " + causeClass.getSimpleName());
    }

    protected ExecutionException withIntegrationCodeWorkflowTableRenamed(Runnable runnable) {
        jdbcTemplate.execute("ALTER TABLE integration_code_workflow RENAME TO integration_code_workflow_unavailable");

        try {
            return catchThrowableOfType(ExecutionException.class, runnable::run);
        } finally {
            jdbcTemplate.execute(
                "ALTER TABLE integration_code_workflow_unavailable RENAME TO integration_code_workflow");
        }
    }
}
