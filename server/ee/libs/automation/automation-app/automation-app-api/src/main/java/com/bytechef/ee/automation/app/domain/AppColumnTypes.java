/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.domain;

import com.bytechef.platform.data.table.domain.ColumnType;
import java.util.Arrays;
import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class AppColumnTypes {

    public static final List<ColumnType> TYPES = Arrays.stream(ColumnType.values())
        .filter(columnType -> columnType != ColumnType.FILE)
        .toList();

    private AppColumnTypes() {
    }
}
