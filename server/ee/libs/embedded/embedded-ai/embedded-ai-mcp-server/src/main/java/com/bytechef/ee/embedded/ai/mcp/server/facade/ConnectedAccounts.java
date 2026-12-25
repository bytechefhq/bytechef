/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.server.facade;

import com.bytechef.ee.embedded.configuration.domain.IntegrationInstance;
import com.bytechef.platform.ai.tool.FromAiResult;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/**
 * The accounts a user connected for one integration. A tool offers them by name once there are at least two.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
record ConnectedAccounts(List<ConnectedAccount> accounts) {

    private static final String ACCOUNT_FIELD_NAME = "account";
    private static final String ALTERNATIVE_ACCOUNT_FIELD_NAME = "connectedAccount";

    record ConnectedAccount(IntegrationInstance integrationInstance, String name) {
    }

    ConnectedAccounts {
        accounts = List.copyOf(accounts);
    }

    /**
     * Returns the field that names the account. A tool that has an {@code account} parameter of its own keeps it.
     */
    static String getFieldName(List<FromAiResult> fromAiResults) {
        return fromAiResults.stream()
            .map(FromAiResult::name)
            .anyMatch(ACCOUNT_FIELD_NAME::equals) ? ALTERNATIVE_ACCOUNT_FIELD_NAME : ACCOUNT_FIELD_NAME;
    }

    /**
     * Returns the names unchanged, except that equal ones get their id, so that a name always means one thing.
     */
    static List<String> getDistinctNames(List<Long> ids, List<String> names) {
        List<String> distinctNames = new ArrayList<>();

        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i);

            long count = names.stream()
                .filter(name::equals)
                .count();

            distinctNames.add(count == 1 ? name : "%s (id %d)".formatted(name, ids.get(i)));
        }

        return distinctNames;
    }

    boolean isSeveral() {
        return accounts.size() > 1;
    }

    ConnectedAccounts filter(Predicate<IntegrationInstance> predicate) {
        return new ConnectedAccounts(
            accounts.stream()
                .filter(account -> predicate.test(account.integrationInstance()))
                .toList());
    }

    List<String> getNames() {
        return accounts.stream()
            .map(ConnectedAccount::name)
            .toList();
    }

    @Nullable
    IntegrationInstance fetchIntegrationInstance(@Nullable String name) {
        return accounts.stream()
            .filter(account -> Objects.equals(account.name(), name))
            .map(ConnectedAccount::integrationInstance)
            .findFirst()
            .orElse(null);
    }

    List<FromAiResult> addField(List<FromAiResult> fromAiResults, String componentName) {
        List<FromAiResult> fields = new ArrayList<>();

        fields.add(
            new FromAiResult(
                getFieldName(fromAiResults), "STRING",
                "The connected " + componentName + " account to use. Ask the user when it isn't clear which one " +
                    "they mean.",
                null, List.copyOf(getNames()), true));
        fields.addAll(fromAiResults);

        return fields;
    }

    Map<String, Object> toAccountRequiredResponse(String componentName, String fieldName) {
        List<String> names = getNames();

        return Map.of(
            "error", "account_required",
            "message",
            "Nothing was done, because it isn't clear which " + componentName + " account to use. Connected " +
                "accounts: " + String.join(", ", names) + ". Ask the user which one they mean, then call this tool " +
                "again with its name in `" + fieldName + "`.",
            "accounts", names);
    }

    static Map<String, Object> removeField(Map<String, Object> request, String fieldName) {
        Map<String, Object> remainingRequest = new HashMap<>(request);

        remainingRequest.remove(fieldName);

        return remainingRequest;
    }
}
