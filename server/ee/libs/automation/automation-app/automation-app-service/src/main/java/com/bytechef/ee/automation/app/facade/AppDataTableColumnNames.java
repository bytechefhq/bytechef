/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.exception.ConfigurationException;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class AppDataTableColumnNames {

    private final Map<String, String> storedColumnNames = new HashMap<>();

    AppDataTableColumnNames(Collection<String> columnNames) {
        for (String columnName : columnNames) {
            storedColumnNames.put(AppDataTableBindingRules.toColumnKey(columnName), columnName);
        }
    }

    boolean contains(String columnName) {
        return storedColumnNames.containsKey(AppDataTableBindingRules.toColumnKey(columnName));
    }

    @Nullable
    String fetchColumnName(String sentColumnName) {
        String storedColumnName = storedColumnNames.get(AppDataTableBindingRules.toColumnKey(sentColumnName));

        if (storedColumnName != null && !storedColumnName.equals(sentColumnName)) {
            throw new ConfigurationException(
                "The column '%s' doesn't exist, use '%s'".formatted(
                    AppInvocationTexts.toName(sentColumnName), storedColumnName),
                AppErrorType.APP_DATA_TABLE_REQUEST_INVALID);
        }

        return storedColumnName;
    }
}
