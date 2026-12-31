/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.exception;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/**
 * @version ee
 */
class AppErrorTypeTest {

    @Test
    void testNameOfNamesEveryConstant() throws IllegalAccessException {
        int constantCount = 0;

        for (Field field : AppErrorType.class.getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers()) && field.getType() == AppErrorType.class) {
                AppErrorType errorType = (AppErrorType) field.get(null);

                assertThat(AppErrorType.nameOf(errorType.getErrorKey())).isEqualTo(field.getName());

                constantCount++;
            }
        }

        assertThat(constantCount).isEqualTo(104);
    }

    @Test
    void testOperationDevelopmentOnlyContinuesTheNumbering() {
        assertThat(AppErrorType.APP_OPERATION_DEVELOPMENT_ONLY.getErrorKey()).isEqualTo(132);
        assertThat(AppErrorType.nameOf(132)).isEqualTo("APP_OPERATION_DEVELOPMENT_ONLY");
    }

    @Test
    void testInstanceConfigurationErrorsContinueTheNumbering() {
        assertThat(AppErrorType.APP_INSTANCE_CONFIGURATION_INVALID.getErrorKey()).isEqualTo(133);
        assertThat(AppErrorType.nameOf(133)).isEqualTo("APP_INSTANCE_CONFIGURATION_INVALID");
        assertThat(AppErrorType.APP_INSTANCE_CONFIGURATION_TOO_LARGE.getErrorKey()).isEqualTo(134);
        assertThat(AppErrorType.nameOf(134)).isEqualTo("APP_INSTANCE_CONFIGURATION_TOO_LARGE");
    }

    @Test
    void testIconInvalidContinuesTheNumbering() {
        assertThat(AppErrorType.APP_ICON_INVALID.getErrorKey()).isEqualTo(135);
        assertThat(AppErrorType.nameOf(135)).isEqualTo("APP_ICON_INVALID");
    }

    @Test
    void testUserAuthUnavailableContinuesTheNumbering() {
        assertThat(AppErrorType.APP_USER_AUTH_UNAVAILABLE.getErrorKey()).isEqualTo(136);
        assertThat(AppErrorType.nameOf(136)).isEqualTo("APP_USER_AUTH_UNAVAILABLE");
    }

    @Test
    void testUserTokenErrorsContinueTheNumbering() {
        assertThat(AppErrorType.APP_USER_REQUIRED.getErrorKey()).isEqualTo(137);
        assertThat(AppErrorType.nameOf(137)).isEqualTo("APP_USER_REQUIRED");
        assertThat(AppErrorType.APP_USER_TOKEN_INVALID.getErrorKey()).isEqualTo(138);
        assertThat(AppErrorType.nameOf(138)).isEqualTo("APP_USER_TOKEN_INVALID");
        assertThat(AppErrorType.APP_USER_FORBIDDEN.getErrorKey()).isEqualTo(139);
        assertThat(AppErrorType.nameOf(139)).isEqualTo("APP_USER_FORBIDDEN");
    }

    @Test
    void testVersionAndDeploymentErrorsContinueTheNumbering() {
        assertThat(AppErrorType.APP_VERSION_NOT_FOUND.getErrorKey()).isEqualTo(140);
        assertThat(AppErrorType.nameOf(140)).isEqualTo("APP_VERSION_NOT_FOUND");
        assertThat(AppErrorType.APP_DEPLOYMENT_NOT_FOUND.getErrorKey()).isEqualTo(141);
        assertThat(AppErrorType.nameOf(141)).isEqualTo("APP_DEPLOYMENT_NOT_FOUND");
        assertThat(AppErrorType.APP_DEPLOYMENT_TERMINAL.getErrorKey()).isEqualTo(144);
        assertThat(AppErrorType.nameOf(144)).isEqualTo("APP_DEPLOYMENT_TERMINAL");
        assertThat(AppErrorType.APP_DEPLOYMENT_URL_INVALID.getErrorKey()).isEqualTo(145);
        assertThat(AppErrorType.nameOf(145)).isEqualTo("APP_DEPLOYMENT_URL_INVALID");
        assertThat(AppErrorType.APP_LIST_LIMIT_INVALID.getErrorKey()).isEqualTo(146);
        assertThat(AppErrorType.nameOf(146)).isEqualTo("APP_LIST_LIMIT_INVALID");
    }

    @Test
    void testProviderDeploymentErrorsContinueTheNumbering() {
        assertThat(AppErrorType.APP_DEPLOYMENT_PROVIDER_UNAVAILABLE.getErrorKey()).isEqualTo(147);
        assertThat(AppErrorType.nameOf(147)).isEqualTo("APP_DEPLOYMENT_PROVIDER_UNAVAILABLE");
        assertThat(AppErrorType.APP_DEPLOYMENT_IN_PROGRESS.getErrorKey()).isEqualTo(148);
        assertThat(AppErrorType.nameOf(148)).isEqualTo("APP_DEPLOYMENT_IN_PROGRESS");
        assertThat(AppErrorType.APP_DEPLOYMENT_PROVIDER_FAILED.getErrorKey()).isEqualTo(149);
        assertThat(AppErrorType.nameOf(149)).isEqualTo("APP_DEPLOYMENT_PROVIDER_FAILED");
    }

    @Test
    void testDeploymentSettingsInvalidContinuesTheNumbering() {
        assertThat(AppErrorType.APP_DEPLOYMENT_SETTINGS_INVALID.getErrorKey()).isEqualTo(150);
        assertThat(AppErrorType.nameOf(150)).isEqualTo("APP_DEPLOYMENT_SETTINGS_INVALID");
    }

    @Test
    void testCategoryInvalidContinuesTheNumbering() {
        assertThat(AppErrorType.APP_CATEGORY_INVALID.getErrorKey()).isEqualTo(151);
        assertThat(AppErrorType.nameOf(151)).isEqualTo("APP_CATEGORY_INVALID");
    }

    @Test
    void testInstanceUrlInvalidContinuesTheNumbering() {
        assertThat(AppErrorType.APP_INSTANCE_URL_INVALID.getErrorKey()).isEqualTo(152);
        assertThat(AppErrorType.nameOf(152)).isEqualTo("APP_INSTANCE_URL_INVALID");
    }

    @Test
    void testDataTableErrorsContinueTheNumbering() {
        assertThat(AppErrorType.APP_DATA_TABLE_NOT_FOUND.getErrorKey()).isEqualTo(161);
        assertThat(AppErrorType.nameOf(161)).isEqualTo("APP_DATA_TABLE_NOT_FOUND");
        assertThat(AppErrorType.APP_DATA_TABLE_BINDING_INVALID.getErrorKey()).isEqualTo(162);
        assertThat(AppErrorType.nameOf(162)).isEqualTo("APP_DATA_TABLE_BINDING_INVALID");
        assertThat(AppErrorType.APP_DATA_TABLE_UNAVAILABLE.getErrorKey()).isEqualTo(163);
        assertThat(AppErrorType.nameOf(163)).isEqualTo("APP_DATA_TABLE_UNAVAILABLE");
        assertThat(AppErrorType.APP_DATA_TABLE_REQUEST_INVALID.getErrorKey()).isEqualTo(164);
        assertThat(AppErrorType.nameOf(164)).isEqualTo("APP_DATA_TABLE_REQUEST_INVALID");
        assertThat(AppErrorType.APP_DATA_TABLE_ROW_NOT_FOUND.getErrorKey()).isEqualTo(165);
        assertThat(AppErrorType.nameOf(165)).isEqualTo("APP_DATA_TABLE_ROW_NOT_FOUND");
        assertThat(AppErrorType.APP_DATA_TABLE_STORAGE_LIMIT_EXCEEDED.getErrorKey()).isEqualTo(166);
        assertThat(AppErrorType.nameOf(166)).isEqualTo("APP_DATA_TABLE_STORAGE_LIMIT_EXCEEDED");
    }

    @Test
    void testCallErrorsContinueTheNumbering() {
        assertThat(AppErrorType.APP_CALL_INVALID.getErrorKey()).isEqualTo(167);
        assertThat(AppErrorType.nameOf(167)).isEqualTo("APP_CALL_INVALID");
        assertThat(AppErrorType.APP_CALL_LIMIT_EXCEEDED.getErrorKey()).isEqualTo(168);
        assertThat(AppErrorType.nameOf(168)).isEqualTo("APP_CALL_LIMIT_EXCEEDED");
        assertThat(AppErrorType.APP_CALL_TOO_LARGE.getErrorKey()).isEqualTo(169);
        assertThat(AppErrorType.nameOf(169)).isEqualTo("APP_CALL_TOO_LARGE");
    }

    @Test
    void testSourceErrorsContinueTheNumbering() {
        assertThat(AppErrorType.SOURCE_NOT_ACCEPTED.getErrorKey()).isEqualTo(170);
        assertThat(AppErrorType.nameOf(170)).isEqualTo("SOURCE_NOT_ACCEPTED");
        assertThat(AppErrorType.SOURCE_FILE_NOT_FOUND.getErrorKey()).isEqualTo(171);
        assertThat(AppErrorType.nameOf(171)).isEqualTo("SOURCE_FILE_NOT_FOUND");
        assertThat(AppErrorType.SOURCE_INVALID.getErrorKey()).isEqualTo(172);
        assertThat(AppErrorType.nameOf(172)).isEqualTo("SOURCE_INVALID");
        assertThat(AppErrorType.SOURCE_TOO_LARGE.getErrorKey()).isEqualTo(173);
        assertThat(AppErrorType.nameOf(173)).isEqualTo("SOURCE_TOO_LARGE");
        assertThat(AppErrorType.SOURCE_CHANGED.getErrorKey()).isEqualTo(174);
        assertThat(AppErrorType.nameOf(174)).isEqualTo("SOURCE_CHANGED");
        assertThat(AppErrorType.SOURCE_PUBLIC_LINK_NOT_ALLOWED.getErrorKey()).isEqualTo(175);
        assertThat(AppErrorType.nameOf(175)).isEqualTo("SOURCE_PUBLIC_LINK_NOT_ALLOWED");
    }

    @Test
    void testPublishErrorsContinueTheNumbering() {
        assertThat(AppErrorType.SOURCE_NOT_PUBLISHED.getErrorKey()).isEqualTo(176);
        assertThat(AppErrorType.nameOf(176)).isEqualTo("SOURCE_NOT_PUBLISHED");
        assertThat(AppErrorType.APP_DRAFT_NOT_ACCEPTED.getErrorKey()).isEqualTo(180);
        assertThat(AppErrorType.nameOf(180)).isEqualTo("APP_DRAFT_NOT_ACCEPTED");
        assertThat(AppErrorType.APP_VERSION_IN_USE.getErrorKey()).isEqualTo(183);
        assertThat(AppErrorType.nameOf(183)).isEqualTo("APP_VERSION_IN_USE");
        assertThat(AppErrorStatuses.toHttpStatus(176)).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(AppErrorStatuses.toHttpStatus(180)).isEqualTo(HttpStatus.CONFLICT);
        assertThat(AppErrorStatuses.toHttpStatus(183)).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void testProjectErrorsLeaveTheReservedNumbersFree() {
        assertThat(AppErrorType.APP_PROJECT_NOT_FOUND.getErrorKey()).isEqualTo(184);
        assertThat(AppErrorType.nameOf(184)).isEqualTo("APP_PROJECT_NOT_FOUND");
        assertThat(AppErrorType.APP_PROJECT_NOT_SUPPORTED.getErrorKey()).isEqualTo(185);
        assertThat(AppErrorType.nameOf(185)).isEqualTo("APP_PROJECT_NOT_SUPPORTED");
        assertThat(AppErrorStatuses.toHttpStatus(184)).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(AppErrorStatuses.toHttpStatus(185)).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void testDraftErrorsContinueTheNumbering() {
        assertThat(AppErrorType.APP_NEEDS_INVALID.getErrorKey()).isEqualTo(186);
        assertThat(AppErrorType.nameOf(186)).isEqualTo("APP_NEEDS_INVALID");
        assertThat(AppErrorType.APP_COMMIT_INVALID.getErrorKey()).isEqualTo(187);
        assertThat(AppErrorType.nameOf(187)).isEqualTo("APP_COMMIT_INVALID");
        assertThat(AppErrorType.APP_FILE_INVALID.getErrorKey()).isEqualTo(188);
        assertThat(AppErrorType.nameOf(188)).isEqualTo("APP_FILE_INVALID");
        assertThat(AppErrorStatuses.toHttpStatus(186)).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(AppErrorStatuses.toHttpStatus(187)).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(AppErrorStatuses.toHttpStatus(188)).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void testPlanErrorContinuesTheNumbering() {
        assertThat(AppErrorType.APP_PLAN_INVALID.getErrorKey()).isEqualTo(190);
        assertThat(AppErrorType.nameOf(190)).isEqualTo("APP_PLAN_INVALID");
        assertThat(AppErrorStatuses.toHttpStatus(190)).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void testSourceUnreadContinuesTheNumbering() {
        assertThat(AppErrorType.APP_SOURCE_UNREAD.getErrorKey()).isEqualTo(191);
        assertThat(AppErrorType.nameOf(191)).isEqualTo("APP_SOURCE_UNREAD");
        assertThat(AppErrorStatuses.toHttpStatus(191)).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void testPlanChangedContinuesTheNumbering() {
        assertThat(AppErrorType.APP_PLAN_CHANGED.getErrorKey()).isEqualTo(192);
        assertThat(AppErrorType.nameOf(192)).isEqualTo("APP_PLAN_CHANGED");
        assertThat(AppErrorStatuses.toHttpStatus(192)).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void testDataTableTimeoutContinuesTheNumbering() {
        assertThat(AppErrorType.APP_DATA_TABLE_TIMEOUT.getErrorKey()).isEqualTo(193);
        assertThat(AppErrorType.nameOf(193)).isEqualTo("APP_DATA_TABLE_TIMEOUT");
        assertThat(AppErrorStatuses.toHttpStatus(193)).isEqualTo(HttpStatus.GATEWAY_TIMEOUT);
    }

    @Test
    void testLinkedDataTableErrorsContinueTheNumbering() {
        assertThat(AppErrorType.APP_DATA_TABLE_LINKED_ROW_NOT_FOUND.getErrorKey()).isEqualTo(194);
        assertThat(AppErrorType.nameOf(194)).isEqualTo("APP_DATA_TABLE_LINKED_ROW_NOT_FOUND");
        assertThat(AppErrorType.APP_DATA_TABLE_ROW_IN_USE.getErrorKey()).isEqualTo(195);
        assertThat(AppErrorType.nameOf(195)).isEqualTo("APP_DATA_TABLE_ROW_IN_USE");
        assertThat(AppErrorType.APP_DATA_TABLE_DELETE_NOT_ALLOWED.getErrorKey()).isEqualTo(196);
        assertThat(AppErrorType.nameOf(196)).isEqualTo("APP_DATA_TABLE_DELETE_NOT_ALLOWED");
        assertThat(AppErrorStatuses.toHttpStatus(194)).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(AppErrorStatuses.toHttpStatus(195)).isEqualTo(HttpStatus.CONFLICT);
        assertThat(AppErrorStatuses.toHttpStatus(196)).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void testNeedsChangedContinuesTheNumbering() {
        assertThat(AppErrorType.APP_NEEDS_CHANGED.getErrorKey()).isEqualTo(197);
        assertThat(AppErrorType.nameOf(197)).isEqualTo("APP_NEEDS_CHANGED");
        assertThat(AppErrorStatuses.toHttpStatus(197)).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void testFileErrorsContinueTheNumbering() {
        assertThat(AppErrorType.APP_FILE_NOT_FOUND.getErrorKey()).isEqualTo(198);
        assertThat(AppErrorType.nameOf(198)).isEqualTo("APP_FILE_NOT_FOUND");
        assertThat(AppErrorStatuses.toHttpStatus(198)).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(AppErrorType.APP_FILE_UPLOAD_NOT_FOUND.getErrorKey()).isEqualTo(199);
        assertThat(AppErrorType.nameOf(199)).isEqualTo("APP_FILE_UPLOAD_NOT_FOUND");
        assertThat(AppErrorStatuses.toHttpStatus(199)).isEqualTo(HttpStatus.CONFLICT);
        assertThat(AppErrorType.APP_FILE_TOO_LARGE.getErrorKey()).isEqualTo(200);
        assertThat(AppErrorType.nameOf(200)).isEqualTo("APP_FILE_TOO_LARGE");
        assertThat(AppErrorStatuses.toHttpStatus(200)).isEqualTo(HttpStatus.CONTENT_TOO_LARGE);
        assertThat(AppErrorType.APP_FILE_EMPTY.getErrorKey()).isEqualTo(201);
        assertThat(AppErrorType.nameOf(201)).isEqualTo("APP_FILE_EMPTY");
        assertThat(AppErrorStatuses.toHttpStatus(201)).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(AppErrorType.APP_FILE_NAME_INVALID.getErrorKey()).isEqualTo(202);
        assertThat(AppErrorType.nameOf(202)).isEqualTo("APP_FILE_NAME_INVALID");
        assertThat(AppErrorStatuses.toHttpStatus(202)).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(AppErrorType.APP_FILE_SPACE_EXCEEDED.getErrorKey()).isEqualTo(203);
        assertThat(AppErrorType.nameOf(203)).isEqualTo("APP_FILE_SPACE_EXCEEDED");
        assertThat(AppErrorStatuses.toHttpStatus(203)).isEqualTo(HttpStatus.INSUFFICIENT_STORAGE);
        assertThat(AppErrorType.APP_FILE_NOT_STORED.getErrorKey()).isEqualTo(204);
        assertThat(AppErrorType.nameOf(204)).isEqualTo("APP_FILE_NOT_STORED");
        assertThat(AppErrorStatuses.toHttpStatus(204)).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(AppErrorType.APP_FILE_NOT_READ.getErrorKey()).isEqualTo(205);
        assertThat(AppErrorType.nameOf(205)).isEqualTo("APP_FILE_NOT_READ");
        assertThat(AppErrorStatuses.toHttpStatus(205)).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(AppErrorType.APP_FILE_NOT_RECEIVED.getErrorKey()).isEqualTo(206);
        assertThat(AppErrorType.nameOf(206)).isEqualTo("APP_FILE_NOT_RECEIVED");
        assertThat(AppErrorStatuses.toHttpStatus(206)).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void testSourceErrorStatuses() {
        assertThat(AppErrorStatuses.toHttpStatus(170)).isEqualTo(HttpStatus.CONFLICT);
        assertThat(AppErrorStatuses.toHttpStatus(171)).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(AppErrorStatuses.toHttpStatus(172)).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(AppErrorStatuses.toHttpStatus(173)).isEqualTo(HttpStatus.CONTENT_TOO_LARGE);
        assertThat(AppErrorStatuses.toHttpStatus(174)).isEqualTo(HttpStatus.CONFLICT);
        assertThat(AppErrorStatuses.toHttpStatus(175)).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void testAgentErrorsContinueTheNumbering() {
        assertThat(AppErrorType.APP_AGENT_UNAVAILABLE.getErrorKey()).isEqualTo(207);
        assertThat(AppErrorType.nameOf(207)).isEqualTo("APP_AGENT_UNAVAILABLE");
        assertThat(AppErrorType.APP_AGENT_NOT_BINDABLE.getErrorKey()).isEqualTo(208);
        assertThat(AppErrorType.nameOf(208)).isEqualTo("APP_AGENT_NOT_BINDABLE");
        assertThat(AppErrorStatuses.toHttpStatus(207)).isEqualTo(HttpStatus.CONFLICT);
        assertThat(AppErrorStatuses.toHttpStatus(208)).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void testChatErrorsContinueTheNumbering() {
        assertThat(AppErrorType.APP_AGENT_NOT_FOUND.getErrorKey()).isEqualTo(209);
        assertThat(AppErrorType.nameOf(209)).isEqualTo("APP_AGENT_NOT_FOUND");
        assertThat(AppErrorStatuses.toHttpStatus(209)).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(AppErrorType.APP_CONVERSATION_NOT_FOUND.getErrorKey()).isEqualTo(210);
        assertThat(AppErrorType.nameOf(210)).isEqualTo("APP_CONVERSATION_NOT_FOUND");
        assertThat(AppErrorStatuses.toHttpStatus(210)).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(AppErrorType.APP_CHAT_ANSWER_RUNNING.getErrorKey()).isEqualTo(211);
        assertThat(AppErrorType.nameOf(211)).isEqualTo("APP_CHAT_ANSWER_RUNNING");
        assertThat(AppErrorStatuses.toHttpStatus(211)).isEqualTo(HttpStatus.CONFLICT);
        assertThat(AppErrorType.APP_CHAT_MESSAGE_INVALID.getErrorKey()).isEqualTo(212);
        assertThat(AppErrorType.nameOf(212)).isEqualTo("APP_CHAT_MESSAGE_INVALID");
        assertThat(AppErrorStatuses.toHttpStatus(212)).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(AppErrorType.APP_CHAT_DAILY_LIMIT_REACHED.getErrorKey()).isEqualTo(213);
        assertThat(AppErrorType.nameOf(213)).isEqualTo("APP_CHAT_DAILY_LIMIT_REACHED");
        assertThat(AppErrorStatuses.toHttpStatus(213)).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
    }

    @Test
    void testNameOfUnknownKeyIsNull() {
        assertThat(AppErrorType.nameOf(999)).isNull();
    }
}
