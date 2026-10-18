/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.web.graphql.error;

import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.exception.ConflictException;
import com.bytechef.ee.ai.hub.exception.ForbiddenException;
import com.bytechef.ee.ai.hub.exception.NotFoundException;
import com.bytechef.ee.ai.hub.exception.TitleGenerationFailedException;
import graphql.ErrorClassification;
import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetchingEnvironment;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnAiHub
public class AiHubGraphQlExceptionResolver extends DataFetcherExceptionResolverAdapter {

    static final String ACCESS_DENIED_ERROR_CODE = "ACCESS_DENIED";
    static final String CONFLICT_ERROR_CODE = "CONFLICT";
    static final String NOT_FOUND_ERROR_CODE = "NOT_FOUND";
    static final String TITLE_GENERATION_FAILED_ERROR_CODE = "TITLE_GENERATION_FAILED";

    private static final Logger log = LoggerFactory.getLogger(AiHubGraphQlExceptionResolver.class);

    @Override
    protected @Nullable GraphQLError resolveToSingleError(
        Throwable throwable, DataFetchingEnvironment dataFetchingEnvironment) {

        if (throwable instanceof NotFoundException) {
            return error(dataFetchingEnvironment, ErrorType.NOT_FOUND, "Not found", NOT_FOUND_ERROR_CODE);
        }

        if (throwable instanceof ForbiddenException) {
            return error(dataFetchingEnvironment, ErrorType.FORBIDDEN, "Access denied", ACCESS_DENIED_ERROR_CODE);
        }

        if (throwable instanceof ConflictException) {
            return error(
                dataFetchingEnvironment, AiHubErrorType.CONFLICT, throwable.getMessage(), CONFLICT_ERROR_CODE);
        }

        if (throwable instanceof TitleGenerationFailedException) {
            log.warn("Chat title generation failed: {}", throwable.getMessage());

            return error(
                dataFetchingEnvironment, ErrorType.INTERNAL_ERROR, "Chat title generation is temporarily unavailable.",
                TITLE_GENERATION_FAILED_ERROR_CODE);
        }

        return null;
    }

    private static GraphQLError error(
        DataFetchingEnvironment dataFetchingEnvironment, ErrorClassification errorClassification, String message,
        String errorCode) {

        return GraphqlErrorBuilder.newError(dataFetchingEnvironment)
            .message(message)
            .errorType(errorClassification)
            .extensions(Map.of("errorCode", errorCode))
            .build();
    }
}
