/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.promotion;

import com.bytechef.ee.automation.app.facade.AppDataTableBindingRules;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.platform.data.table.domain.ColumnType;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
record AppTableVisitors(boolean standalone, boolean signInOff) {

    private static final String WHOEVER_THE_APP_LETS_IN = "whoever the app lets in";

    List<String> describeRows(TableNeed need) {
        List<String> sentences = new ArrayList<>();

        if (standalone) {
            sentences.addAll(describeVisitors(need));
        }

        sentences.addAll(describeFiles(need));

        return sentences;
    }

    String describeSearchers(TableNeed need) {
        return standalone && need.ownerColumn() == null ? WHOEVER_THE_APP_LETS_IN : "everyone who can use the app";
    }

    private List<String> describeFiles(TableNeed need) {
        Map<String, ColumnType> columns = need.columns();

        List<String> fileColumns = columns.entrySet()
            .stream()
            .filter(entry -> entry.getValue() == ColumnType.FILE)
            .map(Map.Entry::getKey)
            .sorted()
            .toList();

        Set<AppDataTableOperation> operations = need.operations();
        List<String> sentences = new ArrayList<>();

        if (!fileColumns.isEmpty() && operations.contains(AppDataTableOperation.READ)) {
            sentences.add(describeOpenFiles(need));
        }

        for (String fileColumn : fileColumns) {
            if (AppDataTableBindingRules.isWritable(need, fileColumn)) {
                sentences.add(
                    "people can add a file to '%s', and files are not checked for viruses".formatted(fileColumn));
            }
        }

        return sentences;
    }

    private String describeOpenFiles(TableNeed need) {
        if (need.ownerColumn() != null) {
            return "through this use of the table, only the person whose row it is can open the file";
        }

        return standalone ? WHOEVER_THE_APP_LETS_IN + " can open these files"
            : "everyone who can see a row can also open its file";
    }

    private List<String> describeVisitors(TableNeed need) {
        List<String> sentences = new ArrayList<>();

        Set<AppDataTableOperation> operations = need.operations();

        if (need.ownerColumn() == null && !operations.isEmpty()) {
            sentences.add(describeOpenRows(operations));
        }

        if (signInOff && need.dependsOnPerson()) {
            sentences.add("this table needs sign-in, which is switched off for this app");
        }

        return sentences;
    }

    private static String describeOpenRows(Set<AppDataTableOperation> operations) {
        if (operations.equals(Set.of(AppDataTableOperation.CREATE))) {
            return WHOEVER_THE_APP_LETS_IN + " can add rows to this table";
        }

        List<String> verbs = operations.stream()
            .sorted()
            .map(AppTableVisitors::toVerb)
            .toList();

        return "%s can %s these rows".formatted(WHOEVER_THE_APP_LETS_IN, joinVerbs(verbs));
    }

    private static String joinVerbs(List<String> verbs) {
        int lastIndex = verbs.size() - 1;

        if (lastIndex == 0) {
            return verbs.getFirst();
        }

        return String.join(", ", verbs.subList(0, lastIndex)) + " and " + verbs.get(lastIndex);
    }

    private static String toVerb(AppDataTableOperation operation) {
        return switch (operation) {
            case READ -> "see";
            case CREATE -> "add";
            case UPDATE -> "change";
            case DELETE -> "delete";
        };
    }
}
