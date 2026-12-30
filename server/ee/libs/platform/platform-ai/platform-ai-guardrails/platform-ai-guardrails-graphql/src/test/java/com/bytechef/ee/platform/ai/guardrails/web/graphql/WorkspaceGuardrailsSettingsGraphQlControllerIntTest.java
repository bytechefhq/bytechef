/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.guardrails.web.graphql;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.ai.guardrails.domain.BlockingMode;
import com.bytechef.ee.platform.ai.guardrails.domain.WorkspaceGuardrailsSettings;
import com.bytechef.ee.platform.ai.guardrails.facade.WorkspaceGuardrailsSettingsFacade;
import com.bytechef.test.config.graphql.GraphQLScalarTypes;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.graphql.test.autoconfigure.GraphQlTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.graphql.execution.RuntimeWiringConfigurer;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(
    classes = {
        WorkspaceGuardrailsSettingsGraphQlController.class,
        WorkspaceGuardrailsSettingsGraphQlControllerIntTest.GraphQlScalarConfiguration.class
    })
@GraphQlTest(
    controllers = WorkspaceGuardrailsSettingsGraphQlController.class,
    properties = {
        "bytechef.edition=ee", "spring.graphql.schema.locations=classpath*:/graphql/"
    })
class WorkspaceGuardrailsSettingsGraphQlControllerIntTest {

    @Autowired
    private GraphQlTester graphQlTester;

    @MockitoBean
    private WorkspaceGuardrailsSettingsFacade workspaceGuardrailsSettingsFacade;

    @Test
    void testWorkspaceGuardrailsSettings() {
        when(workspaceGuardrailsSettingsFacade.fetchWorkspaceGuardrailsSettings(7L))
            .thenReturn(
                Optional.of(
                    new WorkspaceGuardrailsSettings(
                        true, false, true, List.of("falcon"), BlockingMode.REDACT_AND_CONTINUE)));

        graphQlTester.document("""
            {
                workspaceGuardrailsSettings(workspaceId: 7) {
                    blockedTerms blockingMode redactPii redactSecrets scanResponses
                }
            }
            """)
            .execute()
            .path("workspaceGuardrailsSettings")
            .matchesJson("""
                {
                    "blockedTerms": ["falcon"], "blockingMode": "REDACT_AND_CONTINUE", "redactPii": true,
                    "redactSecrets": false, "scanResponses": true
                }
                """);
    }

    @Test
    void testWorkspaceGuardrailsSettingsIsNullWhenNotSet() {
        when(workspaceGuardrailsSettingsFacade.fetchWorkspaceGuardrailsSettings(7L)).thenReturn(Optional.empty());

        graphQlTester.document("{ workspaceGuardrailsSettings(workspaceId: 7) { redactPii } }")
            .execute()
            .path("workspaceGuardrailsSettings")
            .valueIsNull();
    }

    @Test
    void testUpdateWorkspaceGuardrailsSettings() {
        WorkspaceGuardrailsSettings settings = new WorkspaceGuardrailsSettings(
            false, true, false, List.of("falcon"), BlockingMode.BLOCK);

        when(workspaceGuardrailsSettingsFacade.saveWorkspaceGuardrailsSettings(7L, settings)).thenReturn(settings);

        graphQlTester.document("""
            mutation {
                updateWorkspaceGuardrailsSettings(
                    input: {
                        workspaceId: 7, blockedTerms: ["falcon"], blockingMode: BLOCK, redactPii: false,
                        redactSecrets: true, scanResponses: false
                    }) {
                    redactPii redactSecrets
                }
            }
            """)
            .execute()
            .path("updateWorkspaceGuardrailsSettings.redactSecrets")
            .entity(Boolean.class)
            .isEqualTo(true);

        verify(workspaceGuardrailsSettingsFacade).saveWorkspaceGuardrailsSettings(7L, settings);
    }

    @Configuration
    static class GraphQlScalarConfiguration {

        @Bean
        RuntimeWiringConfigurer mapScalarRuntimeWiringConfigurer() {
            return builder -> builder.scalar(GraphQLScalarTypes.mapScalar());
        }
    }
}
