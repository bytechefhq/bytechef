/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.workspaceprompt.web.graphql;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.ai.workspaceprompt.domain.WorkspaceSystemPrompt;
import com.bytechef.ee.platform.ai.workspaceprompt.facade.WorkspaceSystemPromptFacade;
import com.bytechef.test.config.graphql.GraphQLScalarTypes;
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
        WorkspaceSystemPromptGraphQlController.class,
        WorkspaceSystemPromptGraphQlControllerIntTest.GraphQlScalarConfiguration.class
    })
@GraphQlTest(
    controllers = WorkspaceSystemPromptGraphQlController.class,
    properties = {
        "bytechef.edition=ee", "spring.graphql.schema.locations=classpath*:/graphql/"
    })
class WorkspaceSystemPromptGraphQlControllerIntTest {

    @Autowired
    private GraphQlTester graphQlTester;

    @MockitoBean
    private WorkspaceSystemPromptFacade workspaceSystemPromptFacade;

    @Test
    void testWorkspaceSystemPrompt() {
        when(workspaceSystemPromptFacade.fetchWorkspaceSystemPrompt(7L))
            .thenReturn(Optional.of(new WorkspaceSystemPrompt(7L, "Be brief.")));

        graphQlTester.document("{ workspaceSystemPrompt(workspaceId: 7) { prompt workspaceId } }")
            .execute()
            .path("workspaceSystemPrompt.prompt")
            .entity(String.class)
            .isEqualTo("Be brief.")
            .path("workspaceSystemPrompt.workspaceId")
            .entity(String.class)
            .isEqualTo("7");
    }

    @Test
    void testWorkspaceSystemPromptIsNullWhenNotSet() {
        when(workspaceSystemPromptFacade.fetchWorkspaceSystemPrompt(7L)).thenReturn(Optional.empty());

        graphQlTester.document("{ workspaceSystemPrompt(workspaceId: 7) { prompt } }")
            .execute()
            .path("workspaceSystemPrompt")
            .valueIsNull();
    }

    @Test
    void testUpdateWorkspaceSystemPrompt() {
        when(workspaceSystemPromptFacade.saveWorkspaceSystemPrompt(7L, null)).thenReturn(Optional.empty());

        graphQlTester
            .document("mutation { updateWorkspaceSystemPrompt(input: {workspaceId: 7, prompt: null}) { prompt } }")
            .execute()
            .path("updateWorkspaceSystemPrompt")
            .valueIsNull();

        verify(workspaceSystemPromptFacade).saveWorkspaceSystemPrompt(7L, null);
    }

    @Configuration
    static class GraphQlScalarConfiguration {

        @Bean
        RuntimeWiringConfigurer mapScalarRuntimeWiringConfigurer() {
            return builder -> builder.scalar(GraphQLScalarTypes.mapScalar());
        }
    }
}
