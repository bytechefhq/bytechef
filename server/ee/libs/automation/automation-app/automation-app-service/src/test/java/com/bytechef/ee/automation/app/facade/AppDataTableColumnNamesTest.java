/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.exception.ConfigurationException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppDataTableColumnNamesTest {

    private final AppDataTableColumnNames columnNames = new AppDataTableColumnNames(List.of("id", "createdat"));

    @Test
    void testStoredNameIsTaken() {
        assertThat(columnNames.fetchColumnName("createdat")).isEqualTo("createdat");
        assertThat(columnNames.fetchColumnName("id")).isEqualTo("id");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "createdAt", "CREATEDAT", "Createdat"
    })
    void testNameInAnotherCaseIsRefusedWithTheStoredName(String columnName) {
        assertThatThrownBy(() -> columnNames.fetchColumnName(columnName))
            .isInstanceOf(ConfigurationException.class)
            .hasMessage("The column '%s' doesn't exist, use 'createdat'".formatted(columnName))
            .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
            .isEqualTo(AppErrorType.APP_DATA_TABLE_REQUEST_INVALID.getErrorKey());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "created_at", "createdat ", "missing"
    })
    void testUnknownNameIsNotFound(String columnName) {
        assertThat(columnNames.fetchColumnName(columnName)).isNull();
    }
}
