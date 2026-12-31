/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.exception;

import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.exception.AbstractErrorType;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class AppErrorType extends AbstractErrorType {

    /**
     * Marks a response as ByteChef's own app-level error, so a client can tell it from a status a workflow chose.
     */
    public static final String APP_ERROR_HEADER = "X-ByteChef-App-Error";

    public static final AppErrorType APP_NAME_ALREADY_EXISTS = new AppErrorType(100);
    public static final AppErrorType APP_NOT_FOUND = new AppErrorType(101);
    public static final AppErrorType APP_DISABLED = new AppErrorType(102);
    public static final AppErrorType APP_CONNECTION_NOT_FOUND = new AppErrorType(103);
    public static final AppErrorType APP_OPERATION_NOT_ALLOWED = new AppErrorType(104);
    public static final AppErrorType APP_CONNECTION_UNAVAILABLE = new AppErrorType(105);
    public static final AppErrorType APP_PROXY_PATH_REJECTED = new AppErrorType(106);
    public static final AppErrorType APP_PROXY_UNSUPPORTED = new AppErrorType(107);
    public static final AppErrorType APP_EXECUTION_TIMEOUT = new AppErrorType(108);
    public static final AppErrorType APP_BINDING_KEY_INVALID = new AppErrorType(109);
    public static final AppErrorType APP_BINDING_KEY_ALREADY_EXISTS = new AppErrorType(110);
    public static final AppErrorType APP_CONNECTION_NOT_BINDABLE = new AppErrorType(111);
    public static final AppErrorType APP_PROXY_REQUEST_TOO_LARGE = new AppErrorType(112);
    public static final AppErrorType APP_PROXY_RESPONSE_TOO_LARGE = new AppErrorType(113);
    public static final AppErrorType APP_VISIBILITY_UNSUPPORTED = new AppErrorType(114);
    public static final AppErrorType APP_PROXY_REQUEST_INVALID = new AppErrorType(115);
    public static final AppErrorType APP_PROXY_UPSTREAM_UNAVAILABLE = new AppErrorType(116);
    public static final AppErrorType APP_FIELD_TOO_LONG = new AppErrorType(117);
    public static final AppErrorType APP_WORKFLOW_NOT_FOUND = new AppErrorType(118);
    public static final AppErrorType APP_WORKFLOW_UNAVAILABLE = new AppErrorType(119);
    public static final AppErrorType APP_WORKFLOW_INPUT_INVALID = new AppErrorType(120);
    public static final AppErrorType APP_WORKFLOW_RUN_NOT_FOUND = new AppErrorType(121);
    public static final AppErrorType APP_WORKFLOW_NOT_BINDABLE = new AppErrorType(122);

    public static final AppErrorType APP_PROXY_STORAGE_FAILED = new AppErrorType(123);
    public static final AppErrorType APP_API_COLLECTION_NOT_FOUND = new AppErrorType(124);
    public static final AppErrorType APP_API_COLLECTION_NOT_BINDABLE = new AppErrorType(125);
    public static final AppErrorType APP_API_COLLECTION_UNAVAILABLE = new AppErrorType(126);
    public static final AppErrorType APP_API_ENDPOINT_NOT_FOUND = new AppErrorType(127);
    public static final AppErrorType APP_EXECUTION_FAILED = new AppErrorType(128);
    public static final AppErrorType APP_INSTANCE_NOT_FOUND = new AppErrorType(129);
    public static final AppErrorType APP_OPERATION_DEVELOPMENT_ONLY = new AppErrorType(132);
    public static final AppErrorType APP_INSTANCE_CONFIGURATION_INVALID = new AppErrorType(133);
    public static final AppErrorType APP_INSTANCE_CONFIGURATION_TOO_LARGE = new AppErrorType(134);
    public static final AppErrorType APP_ICON_INVALID = new AppErrorType(135);
    public static final AppErrorType APP_USER_AUTH_UNAVAILABLE = new AppErrorType(136);
    public static final AppErrorType APP_USER_REQUIRED = new AppErrorType(137);
    public static final AppErrorType APP_USER_TOKEN_INVALID = new AppErrorType(138);
    public static final AppErrorType APP_USER_FORBIDDEN = new AppErrorType(139);
    public static final AppErrorType APP_VERSION_NOT_FOUND = new AppErrorType(140);
    public static final AppErrorType APP_DEPLOYMENT_NOT_FOUND = new AppErrorType(141);
    public static final AppErrorType APP_DEPLOYMENT_TERMINAL = new AppErrorType(144);
    public static final AppErrorType APP_DEPLOYMENT_URL_INVALID = new AppErrorType(145);
    public static final AppErrorType APP_LIST_LIMIT_INVALID = new AppErrorType(146);
    public static final AppErrorType APP_DEPLOYMENT_PROVIDER_UNAVAILABLE = new AppErrorType(147);
    public static final AppErrorType APP_DEPLOYMENT_IN_PROGRESS = new AppErrorType(148);
    public static final AppErrorType APP_DEPLOYMENT_PROVIDER_FAILED = new AppErrorType(149);
    public static final AppErrorType APP_DEPLOYMENT_SETTINGS_INVALID = new AppErrorType(150);
    public static final AppErrorType APP_CATEGORY_INVALID = new AppErrorType(151);
    public static final AppErrorType APP_INSTANCE_URL_INVALID = new AppErrorType(152);
    public static final AppErrorType APP_TAG_INVALID = new AppErrorType(153);
    public static final AppErrorType BYTECHEF_HOSTING_NOT_ALLOWED = new AppErrorType(158);
    public static final AppErrorType WORKFLOW_SCHEMA_NOT_CLOSED = new AppErrorType(159);
    public static final AppErrorType WORKFLOW_SCHEMA_DECLARES_CALLER = new AppErrorType(160);
    public static final AppErrorType APP_DATA_TABLE_NOT_FOUND = new AppErrorType(161);
    public static final AppErrorType APP_DATA_TABLE_BINDING_INVALID = new AppErrorType(162);
    public static final AppErrorType APP_DATA_TABLE_UNAVAILABLE = new AppErrorType(163);
    public static final AppErrorType APP_DATA_TABLE_REQUEST_INVALID = new AppErrorType(164);
    public static final AppErrorType APP_DATA_TABLE_ROW_NOT_FOUND = new AppErrorType(165);
    public static final AppErrorType APP_DATA_TABLE_STORAGE_LIMIT_EXCEEDED = new AppErrorType(166);
    public static final AppErrorType APP_CALL_INVALID = new AppErrorType(167);
    public static final AppErrorType APP_CALL_LIMIT_EXCEEDED = new AppErrorType(168);
    public static final AppErrorType APP_CALL_TOO_LARGE = new AppErrorType(169);
    public static final AppErrorType SOURCE_NOT_ACCEPTED = new AppErrorType(170);
    public static final AppErrorType SOURCE_FILE_NOT_FOUND = new AppErrorType(171);
    public static final AppErrorType SOURCE_INVALID = new AppErrorType(172);
    public static final AppErrorType SOURCE_TOO_LARGE = new AppErrorType(173);
    public static final AppErrorType SOURCE_CHANGED = new AppErrorType(174);
    public static final AppErrorType SOURCE_PUBLIC_LINK_NOT_ALLOWED = new AppErrorType(175);
    public static final AppErrorType SOURCE_NOT_PUBLISHED = new AppErrorType(176);
    public static final AppErrorType APP_DRAFT_NOT_ACCEPTED = new AppErrorType(180);
    public static final AppErrorType APP_NEEDS_NOT_CONFIRMED = new AppErrorType(181);
    public static final AppErrorType APP_SWITCHED_ON = new AppErrorType(182);
    public static final AppErrorType APP_VERSION_IN_USE = new AppErrorType(183);
    public static final AppErrorType APP_PROJECT_NOT_FOUND = new AppErrorType(184);
    public static final AppErrorType APP_PROJECT_NOT_SUPPORTED = new AppErrorType(185);
    public static final AppErrorType APP_NEEDS_INVALID = new AppErrorType(186);
    public static final AppErrorType APP_COMMIT_INVALID = new AppErrorType(187);
    public static final AppErrorType APP_FILE_INVALID = new AppErrorType(188);
    public static final AppErrorType APP_PREVIEW_NOT_SUPPORTED = new AppErrorType(189);
    public static final AppErrorType APP_PLAN_INVALID = new AppErrorType(190);
    public static final AppErrorType APP_SOURCE_UNREAD = new AppErrorType(191);
    public static final AppErrorType APP_PLAN_CHANGED = new AppErrorType(192);
    public static final AppErrorType APP_DATA_TABLE_TIMEOUT = new AppErrorType(193);
    public static final AppErrorType APP_DATA_TABLE_LINKED_ROW_NOT_FOUND = new AppErrorType(194);
    public static final AppErrorType APP_DATA_TABLE_ROW_IN_USE = new AppErrorType(195);
    public static final AppErrorType APP_DATA_TABLE_DELETE_NOT_ALLOWED = new AppErrorType(196);
    public static final AppErrorType APP_NEEDS_CHANGED = new AppErrorType(197);
    public static final AppErrorType APP_FILE_NOT_FOUND = new AppErrorType(198);
    public static final AppErrorType APP_FILE_UPLOAD_NOT_FOUND = new AppErrorType(199);
    public static final AppErrorType APP_FILE_TOO_LARGE = new AppErrorType(200);
    public static final AppErrorType APP_FILE_EMPTY = new AppErrorType(201);
    public static final AppErrorType APP_FILE_NAME_INVALID = new AppErrorType(202);
    public static final AppErrorType APP_FILE_SPACE_EXCEEDED = new AppErrorType(203);
    public static final AppErrorType APP_FILE_NOT_STORED = new AppErrorType(204);
    public static final AppErrorType APP_FILE_NOT_READ = new AppErrorType(205);
    public static final AppErrorType APP_FILE_NOT_RECEIVED = new AppErrorType(206);
    public static final AppErrorType APP_AGENT_UNAVAILABLE = new AppErrorType(207);
    public static final AppErrorType APP_AGENT_NOT_BINDABLE = new AppErrorType(208);
    public static final AppErrorType APP_AGENT_NOT_FOUND = new AppErrorType(209);
    public static final AppErrorType APP_CONVERSATION_NOT_FOUND = new AppErrorType(210);
    public static final AppErrorType APP_CHAT_ANSWER_RUNNING = new AppErrorType(211);
    public static final AppErrorType APP_CHAT_MESSAGE_INVALID = new AppErrorType(212);
    public static final AppErrorType APP_CHAT_DAILY_LIMIT_REACHED = new AppErrorType(213);
    public static final AppErrorType APP_CHAT_FILE_TYPE_NOT_SUPPORTED = new AppErrorType(214);
    public static final AppErrorType APP_CHAT_REQUEST_CLOSED = new AppErrorType(215);
    public static final AppErrorType APP_CHAT_REQUEST_NOT_ALLOWED = new AppErrorType(216);
    public static final AppErrorType APP_CHAT_REQUEST_INVALID = new AppErrorType(217);
    public static final AppErrorType APP_CHAT_REQUEST_FAILED = new AppErrorType(218);

    private static final Map<Integer, String> NAMES = Map.ofEntries(
        Map.entry(APP_NAME_ALREADY_EXISTS.getErrorKey(), "APP_NAME_ALREADY_EXISTS"),
        Map.entry(APP_NOT_FOUND.getErrorKey(), "APP_NOT_FOUND"),
        Map.entry(APP_DISABLED.getErrorKey(), "APP_DISABLED"),
        Map.entry(APP_CONNECTION_NOT_FOUND.getErrorKey(), "APP_CONNECTION_NOT_FOUND"),
        Map.entry(APP_OPERATION_NOT_ALLOWED.getErrorKey(), "APP_OPERATION_NOT_ALLOWED"),
        Map.entry(APP_CONNECTION_UNAVAILABLE.getErrorKey(), "APP_CONNECTION_UNAVAILABLE"),
        Map.entry(APP_PROXY_PATH_REJECTED.getErrorKey(), "APP_PROXY_PATH_REJECTED"),
        Map.entry(APP_PROXY_UNSUPPORTED.getErrorKey(), "APP_PROXY_UNSUPPORTED"),
        Map.entry(APP_EXECUTION_TIMEOUT.getErrorKey(), "APP_EXECUTION_TIMEOUT"),
        Map.entry(APP_BINDING_KEY_INVALID.getErrorKey(), "APP_BINDING_KEY_INVALID"),
        Map.entry(APP_BINDING_KEY_ALREADY_EXISTS.getErrorKey(), "APP_BINDING_KEY_ALREADY_EXISTS"),
        Map.entry(APP_CONNECTION_NOT_BINDABLE.getErrorKey(), "APP_CONNECTION_NOT_BINDABLE"),
        Map.entry(APP_PROXY_REQUEST_TOO_LARGE.getErrorKey(), "APP_PROXY_REQUEST_TOO_LARGE"),
        Map.entry(APP_PROXY_RESPONSE_TOO_LARGE.getErrorKey(), "APP_PROXY_RESPONSE_TOO_LARGE"),
        Map.entry(APP_VISIBILITY_UNSUPPORTED.getErrorKey(), "APP_VISIBILITY_UNSUPPORTED"),
        Map.entry(APP_PROXY_REQUEST_INVALID.getErrorKey(), "APP_PROXY_REQUEST_INVALID"),
        Map.entry(APP_PROXY_UPSTREAM_UNAVAILABLE.getErrorKey(), "APP_PROXY_UPSTREAM_UNAVAILABLE"),
        Map.entry(APP_FIELD_TOO_LONG.getErrorKey(), "APP_FIELD_TOO_LONG"),
        Map.entry(APP_WORKFLOW_NOT_FOUND.getErrorKey(), "APP_WORKFLOW_NOT_FOUND"),
        Map.entry(APP_WORKFLOW_UNAVAILABLE.getErrorKey(), "APP_WORKFLOW_UNAVAILABLE"),
        Map.entry(APP_WORKFLOW_INPUT_INVALID.getErrorKey(), "APP_WORKFLOW_INPUT_INVALID"),
        Map.entry(APP_WORKFLOW_RUN_NOT_FOUND.getErrorKey(), "APP_WORKFLOW_RUN_NOT_FOUND"),
        Map.entry(APP_WORKFLOW_NOT_BINDABLE.getErrorKey(), "APP_WORKFLOW_NOT_BINDABLE"),
        Map.entry(APP_PROXY_STORAGE_FAILED.getErrorKey(), "APP_PROXY_STORAGE_FAILED"),
        Map.entry(APP_API_COLLECTION_NOT_FOUND.getErrorKey(), "APP_API_COLLECTION_NOT_FOUND"),
        Map.entry(APP_API_COLLECTION_NOT_BINDABLE.getErrorKey(), "APP_API_COLLECTION_NOT_BINDABLE"),
        Map.entry(APP_API_COLLECTION_UNAVAILABLE.getErrorKey(), "APP_API_COLLECTION_UNAVAILABLE"),
        Map.entry(APP_API_ENDPOINT_NOT_FOUND.getErrorKey(), "APP_API_ENDPOINT_NOT_FOUND"),
        Map.entry(APP_EXECUTION_FAILED.getErrorKey(), "APP_EXECUTION_FAILED"),
        Map.entry(APP_INSTANCE_NOT_FOUND.getErrorKey(), "APP_INSTANCE_NOT_FOUND"),
        Map.entry(APP_OPERATION_DEVELOPMENT_ONLY.getErrorKey(), "APP_OPERATION_DEVELOPMENT_ONLY"),
        Map.entry(APP_INSTANCE_CONFIGURATION_INVALID.getErrorKey(), "APP_INSTANCE_CONFIGURATION_INVALID"),
        Map.entry(APP_INSTANCE_CONFIGURATION_TOO_LARGE.getErrorKey(), "APP_INSTANCE_CONFIGURATION_TOO_LARGE"),
        Map.entry(APP_ICON_INVALID.getErrorKey(), "APP_ICON_INVALID"),
        Map.entry(APP_USER_AUTH_UNAVAILABLE.getErrorKey(), "APP_USER_AUTH_UNAVAILABLE"),
        Map.entry(APP_USER_REQUIRED.getErrorKey(), "APP_USER_REQUIRED"),
        Map.entry(APP_USER_TOKEN_INVALID.getErrorKey(), "APP_USER_TOKEN_INVALID"),
        Map.entry(APP_USER_FORBIDDEN.getErrorKey(), "APP_USER_FORBIDDEN"),
        Map.entry(APP_VERSION_NOT_FOUND.getErrorKey(), "APP_VERSION_NOT_FOUND"),
        Map.entry(APP_DEPLOYMENT_NOT_FOUND.getErrorKey(), "APP_DEPLOYMENT_NOT_FOUND"),
        Map.entry(APP_DEPLOYMENT_TERMINAL.getErrorKey(), "APP_DEPLOYMENT_TERMINAL"),
        Map.entry(APP_DEPLOYMENT_URL_INVALID.getErrorKey(), "APP_DEPLOYMENT_URL_INVALID"),
        Map.entry(APP_LIST_LIMIT_INVALID.getErrorKey(), "APP_LIST_LIMIT_INVALID"),
        Map.entry(APP_DEPLOYMENT_PROVIDER_UNAVAILABLE.getErrorKey(), "APP_DEPLOYMENT_PROVIDER_UNAVAILABLE"),
        Map.entry(APP_DEPLOYMENT_IN_PROGRESS.getErrorKey(), "APP_DEPLOYMENT_IN_PROGRESS"),
        Map.entry(APP_DEPLOYMENT_PROVIDER_FAILED.getErrorKey(), "APP_DEPLOYMENT_PROVIDER_FAILED"),
        Map.entry(APP_DEPLOYMENT_SETTINGS_INVALID.getErrorKey(), "APP_DEPLOYMENT_SETTINGS_INVALID"),
        Map.entry(APP_CATEGORY_INVALID.getErrorKey(), "APP_CATEGORY_INVALID"),
        Map.entry(APP_INSTANCE_URL_INVALID.getErrorKey(), "APP_INSTANCE_URL_INVALID"),
        Map.entry(APP_TAG_INVALID.getErrorKey(), "APP_TAG_INVALID"),
        Map.entry(BYTECHEF_HOSTING_NOT_ALLOWED.getErrorKey(), "BYTECHEF_HOSTING_NOT_ALLOWED"),
        Map.entry(WORKFLOW_SCHEMA_NOT_CLOSED.getErrorKey(), "WORKFLOW_SCHEMA_NOT_CLOSED"),
        Map.entry(WORKFLOW_SCHEMA_DECLARES_CALLER.getErrorKey(), "WORKFLOW_SCHEMA_DECLARES_CALLER"),
        Map.entry(APP_DATA_TABLE_NOT_FOUND.getErrorKey(), "APP_DATA_TABLE_NOT_FOUND"),
        Map.entry(APP_DATA_TABLE_BINDING_INVALID.getErrorKey(), "APP_DATA_TABLE_BINDING_INVALID"),
        Map.entry(APP_DATA_TABLE_UNAVAILABLE.getErrorKey(), "APP_DATA_TABLE_UNAVAILABLE"),
        Map.entry(APP_DATA_TABLE_REQUEST_INVALID.getErrorKey(), "APP_DATA_TABLE_REQUEST_INVALID"),
        Map.entry(APP_DATA_TABLE_ROW_NOT_FOUND.getErrorKey(), "APP_DATA_TABLE_ROW_NOT_FOUND"),
        Map.entry(APP_DATA_TABLE_STORAGE_LIMIT_EXCEEDED.getErrorKey(), "APP_DATA_TABLE_STORAGE_LIMIT_EXCEEDED"),
        Map.entry(APP_CALL_INVALID.getErrorKey(), "APP_CALL_INVALID"),
        Map.entry(APP_CALL_LIMIT_EXCEEDED.getErrorKey(), "APP_CALL_LIMIT_EXCEEDED"),
        Map.entry(APP_CALL_TOO_LARGE.getErrorKey(), "APP_CALL_TOO_LARGE"),
        Map.entry(SOURCE_NOT_ACCEPTED.getErrorKey(), "SOURCE_NOT_ACCEPTED"),
        Map.entry(SOURCE_FILE_NOT_FOUND.getErrorKey(), "SOURCE_FILE_NOT_FOUND"),
        Map.entry(SOURCE_INVALID.getErrorKey(), "SOURCE_INVALID"),
        Map.entry(SOURCE_TOO_LARGE.getErrorKey(), "SOURCE_TOO_LARGE"),
        Map.entry(SOURCE_CHANGED.getErrorKey(), "SOURCE_CHANGED"),
        Map.entry(SOURCE_PUBLIC_LINK_NOT_ALLOWED.getErrorKey(), "SOURCE_PUBLIC_LINK_NOT_ALLOWED"),
        Map.entry(SOURCE_NOT_PUBLISHED.getErrorKey(), "SOURCE_NOT_PUBLISHED"),
        Map.entry(APP_DRAFT_NOT_ACCEPTED.getErrorKey(), "APP_DRAFT_NOT_ACCEPTED"),
        Map.entry(APP_NEEDS_NOT_CONFIRMED.getErrorKey(), "APP_NEEDS_NOT_CONFIRMED"),
        Map.entry(APP_SWITCHED_ON.getErrorKey(), "APP_SWITCHED_ON"),
        Map.entry(APP_VERSION_IN_USE.getErrorKey(), "APP_VERSION_IN_USE"),
        Map.entry(APP_PROJECT_NOT_FOUND.getErrorKey(), "APP_PROJECT_NOT_FOUND"),
        Map.entry(APP_PROJECT_NOT_SUPPORTED.getErrorKey(), "APP_PROJECT_NOT_SUPPORTED"),
        Map.entry(APP_NEEDS_INVALID.getErrorKey(), "APP_NEEDS_INVALID"),
        Map.entry(APP_COMMIT_INVALID.getErrorKey(), "APP_COMMIT_INVALID"),
        Map.entry(APP_FILE_INVALID.getErrorKey(), "APP_FILE_INVALID"),
        Map.entry(APP_PREVIEW_NOT_SUPPORTED.getErrorKey(), "APP_PREVIEW_NOT_SUPPORTED"),
        Map.entry(APP_PLAN_INVALID.getErrorKey(), "APP_PLAN_INVALID"),
        Map.entry(APP_SOURCE_UNREAD.getErrorKey(), "APP_SOURCE_UNREAD"),
        Map.entry(APP_PLAN_CHANGED.getErrorKey(), "APP_PLAN_CHANGED"),
        Map.entry(APP_DATA_TABLE_TIMEOUT.getErrorKey(), "APP_DATA_TABLE_TIMEOUT"),
        Map.entry(APP_DATA_TABLE_LINKED_ROW_NOT_FOUND.getErrorKey(), "APP_DATA_TABLE_LINKED_ROW_NOT_FOUND"),
        Map.entry(APP_DATA_TABLE_ROW_IN_USE.getErrorKey(), "APP_DATA_TABLE_ROW_IN_USE"),
        Map.entry(APP_DATA_TABLE_DELETE_NOT_ALLOWED.getErrorKey(), "APP_DATA_TABLE_DELETE_NOT_ALLOWED"),
        Map.entry(APP_NEEDS_CHANGED.getErrorKey(), "APP_NEEDS_CHANGED"),
        Map.entry(APP_FILE_NOT_FOUND.getErrorKey(), "APP_FILE_NOT_FOUND"),
        Map.entry(APP_FILE_UPLOAD_NOT_FOUND.getErrorKey(), "APP_FILE_UPLOAD_NOT_FOUND"),
        Map.entry(APP_FILE_TOO_LARGE.getErrorKey(), "APP_FILE_TOO_LARGE"),
        Map.entry(APP_FILE_EMPTY.getErrorKey(), "APP_FILE_EMPTY"),
        Map.entry(APP_FILE_NAME_INVALID.getErrorKey(), "APP_FILE_NAME_INVALID"),
        Map.entry(APP_FILE_SPACE_EXCEEDED.getErrorKey(), "APP_FILE_SPACE_EXCEEDED"),
        Map.entry(APP_FILE_NOT_STORED.getErrorKey(), "APP_FILE_NOT_STORED"),
        Map.entry(APP_FILE_NOT_READ.getErrorKey(), "APP_FILE_NOT_READ"),
        Map.entry(APP_FILE_NOT_RECEIVED.getErrorKey(), "APP_FILE_NOT_RECEIVED"),
        Map.entry(APP_AGENT_UNAVAILABLE.getErrorKey(), "APP_AGENT_UNAVAILABLE"),
        Map.entry(APP_AGENT_NOT_BINDABLE.getErrorKey(), "APP_AGENT_NOT_BINDABLE"),
        Map.entry(APP_AGENT_NOT_FOUND.getErrorKey(), "APP_AGENT_NOT_FOUND"),
        Map.entry(APP_CONVERSATION_NOT_FOUND.getErrorKey(), "APP_CONVERSATION_NOT_FOUND"),
        Map.entry(APP_CHAT_ANSWER_RUNNING.getErrorKey(), "APP_CHAT_ANSWER_RUNNING"),
        Map.entry(APP_CHAT_MESSAGE_INVALID.getErrorKey(), "APP_CHAT_MESSAGE_INVALID"),
        Map.entry(APP_CHAT_DAILY_LIMIT_REACHED.getErrorKey(), "APP_CHAT_DAILY_LIMIT_REACHED"),
        Map.entry(APP_CHAT_FILE_TYPE_NOT_SUPPORTED.getErrorKey(), "APP_CHAT_FILE_TYPE_NOT_SUPPORTED"),
        Map.entry(APP_CHAT_REQUEST_CLOSED.getErrorKey(), "APP_CHAT_REQUEST_CLOSED"),
        Map.entry(APP_CHAT_REQUEST_NOT_ALLOWED.getErrorKey(), "APP_CHAT_REQUEST_NOT_ALLOWED"),
        Map.entry(APP_CHAT_REQUEST_INVALID.getErrorKey(), "APP_CHAT_REQUEST_INVALID"),
        Map.entry(APP_CHAT_REQUEST_FAILED.getErrorKey(), "APP_CHAT_REQUEST_FAILED"));

    private AppErrorType(int errorKey) {
        super(App.class, errorKey);
    }

    /**
     * Returns the name of the constant carrying {@code errorKey}, or {@code null} when no constant does. The generic
     * error type carries only the numeric key, so this is how a response body names the error.
     */
    public static @Nullable String nameOf(int errorKey) {
        return NAMES.get(errorKey);
    }
}
