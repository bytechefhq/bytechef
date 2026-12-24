/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.promotion;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds.ConnectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.ConfirmedNeeds;
import com.bytechef.ee.automation.app.needs.ConfirmedNeeds.Confirmed;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AppProjectDeploymentPromotionExtensionTest {

    private static final TableNeed ITEMS_NEED = new TableNeed(
        "items", Map.of("name", ColumnType.STRING), Set.of(AppDataTableOperation.READ), null, List.of(), Map.of());

    @Test
    void testConfirmedNeedsWithoutLinksKeepTheirHash() {
        ConfirmedNeeds confirmedNeeds = new ConfirmedNeeds(
            Map.of(), Map.of("items", List.of(new Confirmed<>(ITEMS_NEED, 1051L))),
            Map.of(
                "chat",
                List.of(
                    new Confirmed<>(
                        new ConnectionNeed("slack", 1, List.of("sendMessage"), List.of(), false, List.of()), 7L))),
            Map.of());

        assertThat(AppProjectDeploymentPromotionExtension.hashConfirmedNeeds(confirmedNeeds))
            .isEqualTo("1a2bcdbe2edf20bef481eae2cc7d0030bad0876ff6c5f863ca2d77bdf11dddc5");
    }

    @Test
    void testTheIdsOfLinkedTablesCountInTheHash() {
        String hashWithoutIds = hashItems(Map.of());

        assertThat(hashItems(Map.of("customer", 10L)))
            .isEqualTo(hashItems(Map.of("customer", 10L)))
            .isNotEqualTo(hashItems(Map.of("customer", 20L)))
            .isNotEqualTo(hashItems(Map.of("supplier", 10L)))
            .isNotEqualTo(hashWithoutIds);
    }

    private static String hashItems(Map<String, Long> linkedDataTableIds) {
        return AppProjectDeploymentPromotionExtension.hashConfirmedNeeds(
            new ConfirmedNeeds(
                Map.of(), Map.of("items", List.of(new Confirmed<>(ITEMS_NEED, 1051L, linkedDataTableIds))), Map.of(),
                Map.of()));
    }
}
