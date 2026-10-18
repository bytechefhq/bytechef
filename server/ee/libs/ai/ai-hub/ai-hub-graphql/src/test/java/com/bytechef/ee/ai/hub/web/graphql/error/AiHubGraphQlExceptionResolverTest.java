/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.web.graphql.error;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.ai.hub.exception.ConflictException;
import com.bytechef.ee.ai.hub.exception.ForbiddenException;
import com.bytechef.ee.ai.hub.exception.NotFoundException;
import com.bytechef.ee.ai.hub.exception.TitleGenerationFailedException;
import graphql.GraphQLError;
import graphql.execution.ExecutionStepInfo;
import graphql.language.Field;
import graphql.schema.DataFetchingEnvironment;
import graphql.schema.GraphQLObjectType;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.security.access.AccessDeniedException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiHubGraphQlExceptionResolverTest {

    private final AiHubGraphQlExceptionResolver resolver = new AiHubGraphQlExceptionResolver();

    @Test
    void testResolvesTitleGenerationFailureToATypedErrorCode() {
        GraphQLError error = resolver.resolveToSingleError(
            new TitleGenerationFailedException("Title generation failed: boom", new RuntimeException("boom")),
            newEnvironment());

        assertThat(error).isNotNull();

        Map<String, Object> extensions = error.getExtensions();

        assertThat(extensions).containsEntry(
            "errorCode", AiHubGraphQlExceptionResolver.TITLE_GENERATION_FAILED_ERROR_CODE);
    }

    @Test
    void testDoesNotForwardTheUpstreamProviderMessage() {
        GraphQLError error = resolver.resolveToSingleError(
            new TitleGenerationFailedException(
                "Title generation failed: 400 Your credit balance is too low to access the Anthropic API",
                new RuntimeException("400")),
            newEnvironment());

        assertThat(error).isNotNull();
        assertThat(error.getMessage())
            .doesNotContain("credit balance")
            .doesNotContain("Anthropic");
    }

    @Test
    void testDeclinesUnrelatedExceptions() {
        GraphQLError error = resolver.resolveToSingleError(
            new IllegalStateException("unrelated"), newEnvironment());

        assertThat(error).isNull();
    }

    @Test
    void testLeavesAccessDeniedAndIllegalArgumentToTheGlobalResolver() {
        assertThat(resolver.resolveToSingleError(new AccessDeniedException("denied"), newEnvironment())).isNull();
        assertThat(resolver.resolveToSingleError(new IllegalArgumentException("bad"), newEnvironment())).isNull();
    }

    @Test
    void testMapsNotFoundToNotFoundWithoutTheResourceDetail() {
        GraphQLError error = resolver.resolveToSingleError(
            new NotFoundException("No chat 42 for user 9"), newEnvironment());

        assertThat(error).isNotNull();
        assertThat(error.getErrorType()).isEqualTo(ErrorType.NOT_FOUND);
        assertThat(error.getMessage()).isEqualTo("Not found");
        assertThat(error.getExtensions()).containsEntry("errorCode", "NOT_FOUND");
    }

    @Test
    void testMapsForbiddenToForbiddenWithAFixedMessage() {
        GraphQLError error = resolver.resolveToSingleError(
            new ForbiddenException("Chat 42 belongs to user 3"), newEnvironment());

        assertThat(error).isNotNull();
        assertThat(error.getErrorType()).isEqualTo(ErrorType.FORBIDDEN);
        assertThat(error.getMessage()).isEqualTo("Access denied");
    }

    @Test
    void testMapsConflictToTheConflictClassification() {
        GraphQLError error = resolver.resolveToSingleError(
            new ConflictException("Approval has expired"), newEnvironment());

        assertThat(error).isNotNull();
        assertThat(error.getErrorType()).hasToString("CONFLICT");
        assertThat(error.getMessage()).isEqualTo("Approval has expired");
        assertThat(error.getExtensions()).containsEntry("errorCode", "CONFLICT");
    }

    private static DataFetchingEnvironment newEnvironment() {
        String fieldName = "generateAiHubChatTitle";
        String parentTypeName = "Mutation";

        DataFetchingEnvironment environment = Mockito.mock(DataFetchingEnvironment.class);

        Mockito.when(environment.getField())
            .thenReturn(new Field(fieldName));
        Mockito.when(environment.getParentType())
            .thenReturn(GraphQLObjectType.newObject()
                .name(parentTypeName)
                .build());
        Mockito.when(environment.getExecutionStepInfo())
            .thenReturn(Mockito.mock(ExecutionStepInfo.class));

        return environment;
    }
}
