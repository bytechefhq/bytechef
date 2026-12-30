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

package com.bytechef.graphql.error;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.exception.AbstractErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.ConflictException;
import com.bytechef.exception.NotFoundException;
import com.bytechef.exception.TooManyRequestsException;
import graphql.GraphQLError;
import graphql.Scalars;
import graphql.execution.ExecutionStepInfo;
import graphql.execution.MergedField;
import graphql.execution.ResultPath;
import graphql.language.Field;
import graphql.schema.DataFetchingEnvironment;
import graphql.schema.DataFetchingEnvironmentImpl;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.graphql.execution.ErrorType;

/**
 * @author Ivica Cardic
 */
class GlobalDataFetcherExceptionResolverTest {

    private final GlobalDataFetcherExceptionResolver globalDataFetcherExceptionResolver =
        new GlobalDataFetcherExceptionResolver();

    @Test
    void testIllegalArgumentExceptionResolvesToBadRequestWithItsMessage() {
        GraphQLError graphQLError = globalDataFetcherExceptionResolver.resolveToSingleError(
            new IllegalArgumentException(
                "The component 'infobip' does not contain the 'sendViberBotTextMessage' action."),
            createDataFetchingEnvironment());

        assertThat(graphQLError).isNotNull();
        assertThat(graphQLError.getErrorType()).isEqualTo(ErrorType.BAD_REQUEST);
        assertThat(graphQLError.getMessage())
            .isEqualTo("The component 'infobip' does not contain the 'sendViberBotTextMessage' action.");
    }

    @Test
    void testIllegalArgumentExceptionSubclassResolvesToBadRequest() {
        GraphQLError graphQLError = globalDataFetcherExceptionResolver.resolveToSingleError(
            new NumberFormatException("For input string: \"abc\""), createDataFetchingEnvironment());

        assertThat(graphQLError).isNotNull();
        assertThat(graphQLError.getErrorType()).isEqualTo(ErrorType.BAD_REQUEST);
        assertThat(graphQLError.getMessage()).isEqualTo("For input string: \"abc\"");
    }

    @Test
    void testGraphQlBadRequestExceptionKeepsItsCodeExtension() {
        GraphQLError graphQLError = globalDataFetcherExceptionResolver.resolveToSingleError(
            new GraphQlBadRequestException("ENUM_OUT_OF_RANGE", "Unknown value", Map.of()),
            createDataFetchingEnvironment());

        assertThat(graphQLError).isNotNull();
        assertThat(graphQLError.getErrorType()).isEqualTo(ErrorType.BAD_REQUEST);
        assertThat(graphQLError.getExtensions()).containsEntry("code", "ENUM_OUT_OF_RANGE");
    }

    @Test
    void testNotFoundExceptionResolvesToNotFoundWithItsErrorCode() {
        GraphQLError graphQLError = globalDataFetcherExceptionResolver.resolveToSingleError(
            new NotFoundException("Chat not found", TestErrorType.NOT_FOUND), createDataFetchingEnvironment());

        assertThat(graphQLError).isNotNull();
        assertThat(graphQLError.getErrorType()).isEqualTo(ErrorType.NOT_FOUND);
        assertThat(graphQLError.getMessage()).isEqualTo("Chat not found");
        assertThat(graphQLError.getExtensions()).containsEntry("errorCode", "error.string.100");
    }

    @Test
    void testConflictExceptionResolvesToConflictWithItsErrorCode() {
        GraphQLError graphQLError = globalDataFetcherExceptionResolver.resolveToSingleError(
            new ConflictException("Already decided", TestErrorType.CONFLICT), createDataFetchingEnvironment());

        assertThat(graphQLError).isNotNull();
        assertThat(graphQLError.getErrorType()).isEqualTo(GraphQlErrorType.CONFLICT);
        assertThat(graphQLError.getMessage()).isEqualTo("Already decided");
        assertThat(graphQLError.getExtensions()).containsEntry("errorCode", "error.string.101");
    }

    @Test
    void testTooManyRequestsExceptionResolvesToBadRequestWithItsMessage() {
        GraphQLError graphQLError = globalDataFetcherExceptionResolver.resolveToSingleError(
            new TooManyRequestsException("Limit reached.", null), createDataFetchingEnvironment());

        assertThat(graphQLError).isNotNull();
        assertThat(graphQLError.getErrorType()).isEqualTo(ErrorType.BAD_REQUEST);
        assertThat(graphQLError.getMessage()).isEqualTo("Limit reached.");
        assertThat(graphQLError.getExtensions()).containsEntry("errorCode", "TOO_MANY_REQUESTS");
    }

    @Test
    void testOtherConfigurationExceptionStillResolvesToBadRequest() {
        GraphQLError graphQLError = globalDataFetcherExceptionResolver.resolveToSingleError(
            new ConfigurationException("Invalid", TestErrorType.INVALID), createDataFetchingEnvironment());

        assertThat(graphQLError).isNotNull();
        assertThat(graphQLError.getErrorType()).isEqualTo(ErrorType.BAD_REQUEST);
    }

    @Test
    void testUnmappedExceptionIsLeftToTheDefaultHandler() {
        GraphQLError graphQLError = globalDataFetcherExceptionResolver.resolveToSingleError(
            new IllegalStateException("internal detail"), createDataFetchingEnvironment());

        assertThat(graphQLError).isNull();
    }

    private static DataFetchingEnvironment createDataFetchingEnvironment() {
        MergedField mergedField = MergedField.newMergedField(new Field("workflowNodeParameterDisplayConditions"))
            .build();

        ExecutionStepInfo executionStepInfo = ExecutionStepInfo.newExecutionStepInfo()
            .type(Scalars.GraphQLString)
            .path(ResultPath.rootPath())
            .build();

        return DataFetchingEnvironmentImpl.newDataFetchingEnvironment()
            .mergedField(mergedField)
            .executionStepInfo(executionStepInfo)
            .build();
    }

    private static final class TestErrorType extends AbstractErrorType {

        private static final TestErrorType CONFLICT = new TestErrorType(101);
        private static final TestErrorType INVALID = new TestErrorType(102);
        private static final TestErrorType NOT_FOUND = new TestErrorType(100);

        private TestErrorType(int errorKey) {
            super(String.class, errorKey);
        }
    }
}
