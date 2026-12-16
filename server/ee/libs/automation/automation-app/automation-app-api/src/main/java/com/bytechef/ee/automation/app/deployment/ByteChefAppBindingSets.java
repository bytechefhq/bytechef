/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.deployment;

import com.bytechef.ee.automation.app.domain.AppInstance;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ByteChefAppBindingSets {

    String DATA_TABLES = "dataTables";
    String INPUT_SCHEMA = "inputSchema";
    String WORKFLOWS = "workflows";

    Map<String, Object> of(AppInstance appInstance);

    static List<String> differences(Map<String, ?> bindingSet, Map<String, ?> otherBindingSet) {
        Set<String> differences = new TreeSet<>();

        for (String kind : List.of(DATA_TABLES, WORKFLOWS)) {
            Map<?, ?> bindings = getMap(bindingSet, kind);
            Map<?, ?> otherBindings = getMap(otherBindingSet, kind);

            for (String key : getKeys(bindings, otherBindings)) {
                if (!bindings.containsKey(key) || !otherBindings.containsKey(key)) {
                    differences.add(key);

                    continue;
                }

                Map<?, ?> binding = getMap(bindings, key);
                Map<?, ?> otherBinding = getMap(otherBindings, key);

                for (String attribute : getKeys(binding, otherBinding)) {
                    if (!isSameEntry(binding, otherBinding, attribute)) {
                        differences.add(key + "." + attribute);
                    }
                }
            }
        }

        return List.copyOf(differences);
    }

    static List<String> getUnavailableWorkflowKeys(Map<String, ?> bindingSet) {
        Map<?, ?> workflows = getMap(bindingSet, WORKFLOWS);

        return getKeys(workflows, Map.of())
            .stream()
            .filter(workflowKey -> {
                Map<?, ?> workflow = getMap(workflows, workflowKey);

                return !workflow.containsKey(INPUT_SCHEMA);
            })
            .toList();
    }

    private static Set<String> getKeys(Map<?, ?> map, Map<?, ?> otherMap) {
        Set<String> keys = new TreeSet<>();

        for (Object key : map.keySet()) {
            keys.add(String.valueOf(key));
        }

        for (Object key : otherMap.keySet()) {
            keys.add(String.valueOf(key));
        }

        return keys;
    }

    private static Map<?, ?> getMap(Map<?, ?> map, String key) {
        return map.get(key) instanceof Map<?, ?> value ? value : Map.of();
    }

    private static boolean isSame(@Nullable Object value, @Nullable Object otherValue) {
        if (value instanceof Number number && otherValue instanceof Number otherNumber) {
            BigDecimal decimal = new BigDecimal(number.toString());

            return decimal.compareTo(new BigDecimal(otherNumber.toString())) == 0;
        }

        if (value instanceof Map<?, ?> map && otherValue instanceof Map<?, ?> otherMap) {
            return getKeys(map, otherMap)
                .stream()
                .allMatch(key -> isSameEntry(map, otherMap, key));
        }

        if (value instanceof List<?> list && otherValue instanceof List<?> otherList) {
            if (list.size() != otherList.size()) {
                return false;
            }

            for (int index = 0; index < list.size(); index++) {
                if (!isSame(list.get(index), otherList.get(index))) {
                    return false;
                }
            }

            return true;
        }

        return Objects.equals(value, otherValue);
    }

    private static boolean isSameEntry(Map<?, ?> map, Map<?, ?> otherMap, String key) {
        return map.containsKey(key) == otherMap.containsKey(key) && isSame(map.get(key), otherMap.get(key));
    }
}
