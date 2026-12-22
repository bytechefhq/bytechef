/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.ToLongFunction;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class AppConfirmedRows {

    private AppConfirmedRows() {
    }

    static <T> List<T> latestByKey(
        Collection<T> rows, Function<T, String> keyFunction, ToLongFunction<T> idFunction) {

        Map<String, T> latestRows = new LinkedHashMap<>();

        rows.stream()
            .sorted(Comparator.comparingLong(idFunction))
            .forEach(row -> latestRows.put(keyFunction.apply(row), row));

        return latestRows.values()
            .stream()
            .sorted(Comparator.comparing(keyFunction))
            .toList();
    }
}
