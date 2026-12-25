/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.graphql;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.automation.app.dto.ConfirmedNeedsDTO;
import com.bytechef.ee.automation.app.dto.ConfirmedNeedsDTO.ConfirmedNeedDTO;
import com.bytechef.ee.automation.app.web.graphql.AppConfirmedNeedsGraphQlController.AppConfirmedNeedsResponse;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppConfirmedNeedsGraphQlControllerTest {

    @Test
    void testAConfirmedNeedNamesTheNeedsOfTheLiveVersions() {
        List<Map<String, ?>> liveNeeds = List.of(Map.of("ownerColumn", "requester"));

        AppConfirmedNeedsResponse response = AppConfirmedNeedsGraphQlController.toResponse(
            new ConfirmedNeedsDTO(
                30L,
                List.of(
                    new ConfirmedNeedDTO(
                        "table", "requests", "need-hash", Map.of("tableName", "requests"), 71L, true, false, List.of(),
                        liveNeeds))));

        assertThat(response.needs()).singleElement()
            .satisfies(confirmedNeed -> assertThat(confirmedNeed.liveNeeds()).isEqualTo(liveNeeds));
    }
}
