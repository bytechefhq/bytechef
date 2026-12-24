/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.rest;

import com.bytechef.platform.data.table.execution.domain.DataTableRow;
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
final class ByteChefAppCallResults {

    private ByteChefAppCallResults() {
    }

    static @Nullable Object toJsonValue(@Nullable Object value) {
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
            case LinkKey linkKey -> toLinkObject(linkKey);
            case DataTableRow dataTableRow -> throw new IllegalStateException(
                "The answer holds the whole data table row " + dataTableRow.id());
            case null, default -> value;
        };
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

        double javaScriptNumber = number.doubleValue();

        if (Double.isFinite(javaScriptNumber) &&
            strippedNumber.compareTo(new BigDecimal(Double.toString(javaScriptNumber))) == 0) {

            return strippedNumber.scale() < 0 ? strippedNumber.setScale(0) : strippedNumber;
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
