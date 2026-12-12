/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.tool.apiconnector;

import com.bytechef.ee.platform.apiconnector.configuration.domain.ApiConnector;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record ApiConnectorResult(
    @Nullable Long apiConnectorId, String name, @Nullable String title, int version, boolean enabled) {

    static ApiConnectorResult of(ApiConnector apiConnector) {
        return new ApiConnectorResult(
            apiConnector.getId(), apiConnector.getName(), apiConnector.getTitle(), apiConnector.getVersion(),
            apiConnector.getEnabled());
    }
}
