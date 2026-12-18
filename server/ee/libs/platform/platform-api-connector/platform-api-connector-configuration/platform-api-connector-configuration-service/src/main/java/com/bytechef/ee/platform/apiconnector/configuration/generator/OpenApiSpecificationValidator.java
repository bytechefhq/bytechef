/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.configuration.generator;

import com.bytechef.ee.platform.apiconnector.configuration.exception.ApiConnectorErrorType;
import com.bytechef.exception.ConfigurationException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class OpenApiSpecificationValidator {

    private static final List<String> HTTP_METHODS = List.of(
        "delete", "get", "head", "options", "patch", "post", "put", "trace");
    private static final int MAX_LISTED_OPERATIONS = 5;

    private OpenApiSpecificationValidator() {
    }

    public static void validate(String specification) {
        if (!(load(specification) instanceof Map<?, ?> specificationMap)) {
            throw createException("The file is not an OpenAPI document; upload an OpenAPI 3 document in YAML or JSON");
        }

        if (specificationMap.containsKey("swagger")) {
            throw createException(
                "Swagger 2.0 documents are not supported; convert the document to OpenAPI 3 and try again");
        }

        String externalReference = findExternalReference(specificationMap);

        if (externalReference != null) {
            throw createException(
                "The document refers to another file or address: '%s'. Put everything in one document and try again"
                    .formatted(externalReference));
        }

        validateOperationIds(specificationMap);
    }

    private static ConfigurationException createException(String message) {
        return new ConfigurationException(message, ApiConnectorErrorType.INVALID_API_CONNECTOR_DEFINITION);
    }

    private static @Nullable String findExternalReference(@Nullable Object node) {
        if (node instanceof Map<?, ?> map) {
            if (map.get("$ref") instanceof String reference && !StringUtils.startsWith(reference, "#")) {
                return reference;
            }

            return findExternalReference(map.values());
        }

        if (node instanceof Iterable<?> items) {
            for (Object item : items) {
                String externalReference = findExternalReference(item);

                if (externalReference != null) {
                    return externalReference;
                }
            }
        }

        return null;
    }

    private static @Nullable Object load(String specification) {
        LoaderOptions loaderOptions = new LoaderOptions();

        loaderOptions.setCodePointLimit(Integer.MAX_VALUE);

        Yaml yaml = new Yaml(new SafeConstructor(loaderOptions));

        try {
            return yaml.load(specification);
        } catch (YAMLException exception) {
            throw new ConfigurationException(
                "The document is not valid YAML or JSON: " + exception.getMessage(), exception,
                ApiConnectorErrorType.INVALID_API_CONNECTOR_DEFINITION);
        }
    }

    private static void validateOperationIds(Map<?, ?> specificationMap) {
        if (!(specificationMap.get("paths") instanceof Map<?, ?> paths)) {
            return;
        }

        List<String> operations = new ArrayList<>();

        for (Map.Entry<?, ?> entry : paths.entrySet()) {
            if (!(entry.getValue() instanceof Map<?, ?> pathItem)) {
                continue;
            }

            for (String httpMethod : HTTP_METHODS) {
                if (pathItem.get(httpMethod) instanceof Map<?, ?> operation && isOperationIdMissing(operation)) {
                    operations.add(StringUtils.upperCase(httpMethod) + " " + entry.getKey());
                }
            }
        }

        if (operations.isEmpty()) {
            return;
        }

        int operationCount = operations.size();

        String listedOperations = String.join(
            ", ", operations.subList(0, Math.min(operationCount, MAX_LISTED_OPERATIONS)));

        if (operationCount > MAX_LISTED_OPERATIONS) {
            listedOperations += " and %s more".formatted(operationCount - MAX_LISTED_OPERATIONS);
        }

        throw createException("Every operation needs an operationId; it is missing for " + listedOperations);
    }

    private static boolean isOperationIdMissing(Map<?, ?> operation) {
        Object operationId = operation.get("operationId");

        return operationId == null || StringUtils.isBlank(operationId.toString());
    }
}
