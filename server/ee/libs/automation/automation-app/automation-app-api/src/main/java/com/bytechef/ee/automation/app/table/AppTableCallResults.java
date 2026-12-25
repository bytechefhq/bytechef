/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.table;

import com.bytechef.ee.automation.app.dto.AppTableOptionsDTO;
import com.bytechef.ee.automation.app.dto.AppTablePageDTO;
import com.bytechef.ee.automation.app.dto.AppTableSummaryDTO;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.data.table.execution.domain.DataTableRowGroups.Group;
import com.bytechef.platform.data.table.execution.domain.DataTableRowGroups.LinkKey;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.sql.Time;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class AppTableCallResults {

    private static final BigDecimal MAX_SAFE_INTEGER = BigDecimal.valueOf(9007199254740991L);

    private AppTableCallResults() {
    }

    public static @Nullable Object toJsonValue(@Nullable Object value) {
        return switch (value) {
            case Map<?, ?> map -> toJsonObject(map);
            case Collection<?> collection -> toJsonArray(collection);
            case java.sql.Date date -> String.valueOf(date.toLocalDate());
            case LocalDate localDate -> String.valueOf(localDate);
            case Time time -> String.valueOf(time.toLocalTime());
            case Date date -> String.valueOf(date.toInstant());
            case BigDecimal number -> toJsonNumber(number);
            case BigInteger number -> toJsonNumber(new BigDecimal(number));
            case Long number -> toJsonNumber(BigDecimal.valueOf(number));
            case Double number when isUnsafeWholeNumber(number) -> toJsonNumber(new BigDecimal(number.toString()));
            case Float number when isUnsafeWholeNumber(number) -> toJsonNumber(new BigDecimal(number.toString()));
            case LinkKey linkKey -> toLinkObject(linkKey);
            case DataTableRow dataTableRow -> throw new IllegalStateException(
                "The answer holds the whole data table row " + dataTableRow.id());
            case null, default -> value;
        };
    }

    public static Map<String, Object> toJson(AppTablePageDTO appTablePageDTO) {
        Map<String, Object> page = new LinkedHashMap<>();

        page.put("rows", appTablePageDTO.rows());
        page.put("total", appTablePageDTO.total());

        return page;
    }

    public static Map<String, Object> toJson(AppTableSummaryDTO appTableSummaryDTO) {
        List<Map<String, Object>> groups = new ArrayList<>();

        for (Group group : appTableSummaryDTO.groups()) {
            Map<String, Object> groupValues = new LinkedHashMap<>();

            groupValues.put("keys", group.keys());
            groupValues.put("values", group.values());

            groups.add(groupValues);
        }

        Map<String, Object> summary = new LinkedHashMap<>();

        summary.put("groups", groups);
        summary.put("isTruncated", appTableSummaryDTO.truncated());
        summary.put("timeZone", appTableSummaryDTO.timeZone());

        return summary;
    }

    public static Map<String, Object> toJson(AppTableOptionsDTO appTableOptionsDTO) {
        Map<String, Object> options = new LinkedHashMap<>();

        options.put("options", appTableOptionsDTO.options());
        options.put("isTruncated", appTableOptionsDTO.truncated());

        return options;
    }

    private static boolean isUnsafeWholeNumber(double number) {
        return Double.isFinite(number) && Math.abs(number) > MAX_SAFE_INTEGER.doubleValue();
    }

    private static List<Object> toJsonArray(Collection<?> collection) {
        List<Object> jsonArray = new ArrayList<>(collection.size());

        for (Object item : collection) {
            jsonArray.add(toJsonValue(item));
        }

        return jsonArray;
    }

    private static Object toJsonNumber(BigDecimal number) {
        BigDecimal strippedNumber = number.stripTrailingZeros();

        if (strippedNumber.scale() <= 0) {
            BigDecimal absoluteNumber = strippedNumber.abs();

            return absoluteNumber.compareTo(MAX_SAFE_INTEGER) > 0
                ? strippedNumber.toPlainString() : strippedNumber.setScale(0);
        }

        double javaScriptNumber = number.doubleValue();

        if (Double.isFinite(javaScriptNumber) &&
            strippedNumber.compareTo(new BigDecimal(Double.toString(javaScriptNumber))) == 0) {

            return strippedNumber;
        }

        return strippedNumber.toPlainString();
    }

    private static Map<String, Object> toLinkObject(LinkKey linkKey) {
        Map<String, Object> linkObject = new LinkedHashMap<>();

        linkObject.put("id", toJsonNumber(BigDecimal.valueOf(linkKey.id())));
        linkObject.put("label", linkKey.label());

        return linkObject;
    }

    private static Map<String, Object> toJsonObject(Map<?, ?> map) {
        Map<String, Object> jsonObject = new LinkedHashMap<>();

        for (Map.Entry<?, ?> entry : map.entrySet()) {
            jsonObject.put(String.valueOf(entry.getKey()), toJsonValue(entry.getValue()));
        }

        return jsonObject;
    }
}
