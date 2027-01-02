/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.exception;

import org.springframework.http.HttpStatus;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class AppErrorStatuses {

    private AppErrorStatuses() {
    }

    public static HttpStatus toHttpStatus(int errorKey) {
        if (errorKey == AppErrorType.APP_NOT_FOUND.getErrorKey() ||
            errorKey == AppErrorType.APP_AGENT_NOT_FOUND.getErrorKey() ||
            errorKey == AppErrorType.APP_CONNECTION_NOT_FOUND.getErrorKey() ||
            errorKey == AppErrorType.APP_CONVERSATION_NOT_FOUND.getErrorKey() ||
            errorKey == AppErrorType.APP_WORKFLOW_NOT_FOUND.getErrorKey() ||
            errorKey == AppErrorType.APP_WORKFLOW_RUN_NOT_FOUND.getErrorKey() ||
            errorKey == AppErrorType.APP_API_COLLECTION_NOT_FOUND.getErrorKey() ||
            errorKey == AppErrorType.APP_DATA_TABLE_NOT_FOUND.getErrorKey() ||
            errorKey == AppErrorType.APP_DATA_TABLE_ROW_NOT_FOUND.getErrorKey() ||
            errorKey == AppErrorType.APP_API_ENDPOINT_NOT_FOUND.getErrorKey() ||
            errorKey == AppErrorType.APP_FILE_NOT_FOUND.getErrorKey() ||
            errorKey == AppErrorType.APP_INSTANCE_NOT_FOUND.getErrorKey() ||
            errorKey == AppErrorType.APP_VERSION_NOT_FOUND.getErrorKey() ||
            errorKey == AppErrorType.APP_DEPLOYMENT_NOT_FOUND.getErrorKey() ||
            errorKey == AppErrorType.APP_PROJECT_NOT_FOUND.getErrorKey() ||
            errorKey == AppErrorType.SOURCE_FILE_NOT_FOUND.getErrorKey() ||
            errorKey == AppErrorType.SOURCE_NOT_PUBLISHED.getErrorKey()) {

            return HttpStatus.NOT_FOUND;
        }

        if (errorKey == AppErrorType.APP_USER_REQUIRED.getErrorKey() ||
            errorKey == AppErrorType.APP_USER_TOKEN_INVALID.getErrorKey()) {

            return HttpStatus.UNAUTHORIZED;
        }

        if (errorKey == AppErrorType.APP_DISABLED.getErrorKey() ||
            errorKey == AppErrorType.APP_OPERATION_NOT_ALLOWED.getErrorKey() ||
            errorKey == AppErrorType.APP_OPERATION_DEVELOPMENT_ONLY.getErrorKey() ||
            errorKey == AppErrorType.APP_CHAT_REQUEST_NOT_ALLOWED.getErrorKey() ||
            errorKey == AppErrorType.APP_USER_FORBIDDEN.getErrorKey()) {

            return HttpStatus.FORBIDDEN;
        }

        if (errorKey == AppErrorType.APP_CONNECTION_UNAVAILABLE.getErrorKey() ||
            errorKey == AppErrorType.APP_PROXY_UNSUPPORTED.getErrorKey() ||
            errorKey == AppErrorType.APP_BINDING_KEY_ALREADY_EXISTS.getErrorKey() ||
            errorKey == AppErrorType.APP_WORKFLOW_UNAVAILABLE.getErrorKey() ||
            errorKey == AppErrorType.APP_AGENT_UNAVAILABLE.getErrorKey() ||
            errorKey == AppErrorType.APP_CHAT_ANSWER_RUNNING.getErrorKey() ||
            errorKey == AppErrorType.APP_CHAT_REQUEST_CLOSED.getErrorKey() ||
            errorKey == AppErrorType.APP_CHAT_REQUEST_FAILED.getErrorKey() ||
            errorKey == AppErrorType.WORKFLOW_SCHEMA_NOT_CLOSED.getErrorKey() ||
            errorKey == AppErrorType.WORKFLOW_SCHEMA_DECLARES_CALLER.getErrorKey() ||
            errorKey == AppErrorType.APP_API_COLLECTION_UNAVAILABLE.getErrorKey() ||
            errorKey == AppErrorType.APP_DATA_TABLE_DELETE_NOT_ALLOWED.getErrorKey() ||
            errorKey == AppErrorType.APP_DATA_TABLE_ROW_IN_USE.getErrorKey() ||
            errorKey == AppErrorType.APP_DATA_TABLE_UNAVAILABLE.getErrorKey() ||
            errorKey == AppErrorType.APP_FILE_UPLOAD_NOT_FOUND.getErrorKey() ||
            errorKey == AppErrorType.APP_NAME_ALREADY_EXISTS.getErrorKey() ||
            errorKey == AppErrorType.APP_USER_AUTH_UNAVAILABLE.getErrorKey() ||
            errorKey == AppErrorType.APP_DRAFT_NOT_ACCEPTED.getErrorKey() ||
            errorKey == AppErrorType.APP_PLAN_CHANGED.getErrorKey() ||
            errorKey == AppErrorType.APP_SOURCE_UNREAD.getErrorKey() ||
            errorKey == AppErrorType.APP_NEEDS_CHANGED.getErrorKey() ||
            errorKey == AppErrorType.APP_NEEDS_NOT_CONFIRMED.getErrorKey() ||
            errorKey == AppErrorType.APP_SWITCHED_ON.getErrorKey() ||
            errorKey == AppErrorType.APP_VERSION_IN_USE.getErrorKey() ||
            errorKey == AppErrorType.APP_DEPLOYMENT_TERMINAL.getErrorKey() ||
            errorKey == AppErrorType.APP_DEPLOYMENT_PROVIDER_UNAVAILABLE.getErrorKey() ||
            errorKey == AppErrorType.APP_DEPLOYMENT_IN_PROGRESS.getErrorKey() ||
            errorKey == AppErrorType.SOURCE_CHANGED.getErrorKey() ||
            errorKey == AppErrorType.SOURCE_NOT_ACCEPTED.getErrorKey() ||
            errorKey == AppErrorType.SOURCE_PUBLIC_LINK_NOT_ALLOWED.getErrorKey()) {

            return HttpStatus.CONFLICT;
        }

        if (errorKey == AppErrorType.APP_EXECUTION_TIMEOUT.getErrorKey() ||
            errorKey == AppErrorType.APP_DATA_TABLE_TIMEOUT.getErrorKey()) {

            return HttpStatus.GATEWAY_TIMEOUT;
        }

        if (errorKey == AppErrorType.APP_CALL_TOO_LARGE.getErrorKey() ||
            errorKey == AppErrorType.APP_FILE_TOO_LARGE.getErrorKey() ||
            errorKey == AppErrorType.APP_PROXY_REQUEST_TOO_LARGE.getErrorKey() ||
            errorKey == AppErrorType.APP_INSTANCE_CONFIGURATION_TOO_LARGE.getErrorKey() ||
            errorKey == AppErrorType.SOURCE_TOO_LARGE.getErrorKey()) {

            return HttpStatus.CONTENT_TOO_LARGE;
        }

        if (errorKey == AppErrorType.APP_PROXY_RESPONSE_TOO_LARGE.getErrorKey() ||
            errorKey == AppErrorType.APP_PROXY_UPSTREAM_UNAVAILABLE.getErrorKey() ||
            errorKey == AppErrorType.APP_DEPLOYMENT_PROVIDER_FAILED.getErrorKey()) {

            return HttpStatus.BAD_GATEWAY;
        }

        if (errorKey == AppErrorType.APP_FILE_NOT_READ.getErrorKey() ||
            errorKey == AppErrorType.APP_FILE_NOT_STORED.getErrorKey() ||
            errorKey == AppErrorType.APP_PROXY_STORAGE_FAILED.getErrorKey() ||
            errorKey == AppErrorType.APP_EXECUTION_FAILED.getErrorKey()) {

            return HttpStatus.INTERNAL_SERVER_ERROR;
        }

        if (errorKey == AppErrorType.APP_DATA_TABLE_STORAGE_LIMIT_EXCEEDED.getErrorKey() ||
            errorKey == AppErrorType.APP_FILE_SPACE_EXCEEDED.getErrorKey()) {

            return HttpStatus.INSUFFICIENT_STORAGE;
        }

        if (errorKey == AppErrorType.APP_CALL_LIMIT_EXCEEDED.getErrorKey() ||
            errorKey == AppErrorType.APP_CHAT_DAILY_LIMIT_REACHED.getErrorKey()) {

            return HttpStatus.TOO_MANY_REQUESTS;
        }

        if (errorKey == AppErrorType.APP_CHAT_FILE_TYPE_NOT_SUPPORTED.getErrorKey()) {
            return HttpStatus.UNSUPPORTED_MEDIA_TYPE;
        }

        return HttpStatus.BAD_REQUEST;
    }
}
