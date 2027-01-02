/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.platform.data.table.domain.ColumnType;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppColumnTypesTest {

    @Test
    void testTypesAreAllColumnTypes() {
        assertThat(AppColumnTypes.TYPES).containsExactly(ColumnType.values());
    }

    @Test
    void testPlanTypesLeaveOutFile() {
        assertThat(AppColumnTypes.PLAN_TYPES).containsExactly(
            ColumnType.STRING, ColumnType.NUMBER, ColumnType.INTEGER, ColumnType.DATE, ColumnType.DATE_TIME,
            ColumnType.BOOLEAN, ColumnType.LINK);
    }
}
