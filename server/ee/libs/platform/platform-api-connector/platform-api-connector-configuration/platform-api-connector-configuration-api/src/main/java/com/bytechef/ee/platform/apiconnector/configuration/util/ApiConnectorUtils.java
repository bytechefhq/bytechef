/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.configuration.util;

import com.bytechef.ee.platform.apiconnector.configuration.domain.ApiConnector;
import com.bytechef.ee.platform.apiconnector.configuration.service.ApiConnectorService;
import java.util.Optional;
import java.util.function.Function;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class ApiConnectorUtils {

    private ApiConnectorUtils() {
    }

    public static <T> Optional<T> readFiles(
        ApiConnector apiConnector, ApiConnectorService apiConnectorService, Function<ApiConnector, T> readFunction) {

        try {
            return Optional.of(readFunction.apply(apiConnector));
        } catch (RuntimeException exception) {
            Optional<ApiConnector> currentApiConnectorOptional = apiConnectorService.fetchApiConnector(
                apiConnector.getId());

            if (currentApiConnectorOptional.isEmpty()) {
                return Optional.empty();
            }

            ApiConnector currentApiConnector = currentApiConnectorOptional.get();

            if (currentApiConnector.getVersion() == apiConnector.getVersion()) {
                throw exception;
            }

            return readFiles(currentApiConnector, apiConnectorService, readFunction);
        }
    }
}
