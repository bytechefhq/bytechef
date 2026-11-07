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

package com.bytechef.automation.data.table.tool.datatable;

import com.bytechef.platform.data.table.domain.ReservedColumns;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.apache.commons.lang3.StringUtils;

/**
 * @author Ivica Cardic
 */
final class CsvColumnNames {

    private static final int MAX_LENGTH = 63;
    private static final String RESERVED_PREFIX = "source_";

    private CsvColumnNames() {
    }

    static List<String> toColumnNames(List<String> headers) {
        List<String> columnNames = new ArrayList<>(headers.size());
        Set<String> usedNames = new HashSet<>();

        for (int i = 0; i < headers.size(); i++) {
            String baseName = toBaseName(headers.get(i), i + 1);
            String columnName = baseName;
            int suffix = 2;

            while (!usedNames.add(columnName)) {
                columnName = withSuffix(baseName, "_" + suffix);

                suffix++;
            }

            columnNames.add(columnName);
        }

        return columnNames;
    }

    private static String toBaseName(String header, int position) {
        String strippedHeader = StringUtils.stripAccents(header);

        String name = strippedHeader.replaceAll("[^A-Za-z0-9_]+", "_");

        if (!name.equals(header)) {
            name = StringUtils.strip(name, "_");
        }

        name = name.toLowerCase(Locale.ROOT);

        if (StringUtils.isEmpty(name)) {
            return "column_" + position;
        }

        if (Character.isDigit(name.charAt(0))) {
            name = "_" + name;
        }

        if (ReservedColumns.isReserved(name)) {
            name = RESERVED_PREFIX + name;
        }

        return StringUtils.left(name, MAX_LENGTH);
    }

    private static String withSuffix(String name, String suffix) {
        return StringUtils.left(name, MAX_LENGTH - suffix.length()) + suffix;
    }
}
