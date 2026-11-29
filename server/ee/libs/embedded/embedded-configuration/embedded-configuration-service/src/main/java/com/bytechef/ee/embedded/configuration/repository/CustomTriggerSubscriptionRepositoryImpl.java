/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.repository;

import com.bytechef.ee.embedded.configuration.domain.TriggerSubscription;
import com.bytechef.ee.embedded.configuration.domain.TriggerSubscriptionStatus;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jdbc.core.JdbcAggregateOperations;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class CustomTriggerSubscriptionRepositoryImpl implements CustomTriggerSubscriptionRepository {

    private static final String ORDER_BY = " ORDER BY CASE WHEN connected_user_trigger_subscription.status IN ("
        + TriggerSubscriptionStatus.CONNECTION_ERROR.ordinal() + ", " + TriggerSubscriptionStatus.FAILED.ordinal()
        + ") THEN 0 WHEN connected_user_trigger_subscription.status = " + TriggerSubscriptionStatus.DISABLED.ordinal()
        + " THEN 1 ELSE 2 END, connected_user_trigger_subscription.id DESC ";

    private final JdbcAggregateOperations jdbcAggregateOperations;
    private final JdbcClient jdbcClient;

    @SuppressFBWarnings("EI")
    CustomTriggerSubscriptionRepositoryImpl(JdbcAggregateOperations jdbcAggregateOperations, JdbcClient jdbcClient) {
        this.jdbcAggregateOperations = jdbcAggregateOperations;
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Page<TriggerSubscription> findAll(
        int environment, @Nullable String search, @Nullable String componentName, @Nullable Integer status,
        Pageable pageable) {

        List<String> conditions = new ArrayList<>();
        List<Object> arguments = new ArrayList<>();

        conditions.add("connected_user_trigger_subscription.environment = ?");

        arguments.add(environment);

        if (StringUtils.isNotBlank(search)) {
            conditions.add("""
                (LOWER(connected_user.external_id) LIKE ? ESCAPE '\\' OR LOWER(connected_user.name) LIKE ? ESCAPE '\\'
                    OR LOWER(connected_user.email) LIKE ? ESCAPE '\\'
                    OR LOWER(connected_user_trigger_subscription.name) LIKE ? ESCAPE '\\'
                    OR LOWER(connected_user_trigger_subscription.external_id) LIKE ? ESCAPE '\\')""");

            String searchPattern = toContainsPattern(search);

            for (int index = 0; index < 5; index++) {
                arguments.add(searchPattern);
            }
        }

        if (StringUtils.isNotBlank(componentName)) {
            conditions.add("connected_user_trigger_subscription.component_name = ?");

            arguments.add(componentName);
        }

        if (status != null) {
            conditions.add("connected_user_trigger_subscription.status = ?");

            arguments.add(status);
        }

        String fromWhere = " FROM connected_user_trigger_subscription JOIN connected_user"
            + " ON connected_user.id = connected_user_trigger_subscription.connected_user_id WHERE "
            + String.join(" AND ", conditions) + " ";

        long total = jdbcClient.sql("SELECT COUNT(connected_user_trigger_subscription.id)" + fromWhere)
            .params(arguments)
            .query(Long.class)
            .single();

        if (total == 0) {
            return new PageImpl<>(List.of(), pageable, 0);
        }

        List<Long> ids = jdbcClient
            .sql(
                "SELECT connected_user_trigger_subscription.id" + fromWhere + ORDER_BY + "LIMIT %d OFFSET %d"
                    .formatted(pageable.getPageSize(), pageable.getOffset()))
            .params(arguments)
            .query(Long.class)
            .list();

        List<TriggerSubscription> triggerSubscriptions = new ArrayList<>(
            jdbcAggregateOperations.findAllById(ids, TriggerSubscription.class));

        triggerSubscriptions.sort(
            Comparator.comparingInt(triggerSubscription -> ids.indexOf(Objects.requireNonNull(
                triggerSubscription.getId()))));

        return new PageImpl<>(triggerSubscriptions, pageable, total);
    }

    private static String toContainsPattern(String search) {
        String escapedSearch = search.toLowerCase(Locale.ROOT)
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_");

        return "%" + escapedSearch + "%";
    }
}
