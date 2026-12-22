/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.huawei.cloud;

import com.bytechef.platform.component.ComponentConnection;
import java.net.URI;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * @author Ivica Cardic
 * @version ee
 */
record HuaweiCloudConnectionSettings(
    String accessKeyId, String secretAccessKey, String region, String projectId, String endpointSuffix) {

    static final String ACCESS_KEY_ID = "accessKeyId";
    static final String ENDPOINT_SUFFIX = "endpointSuffix";
    static final String PROJECT_ID = "projectId";
    static final String REGION = "region";
    static final String SECRET_ACCESS_KEY = "secretAccessKey";

    private static final String DEFAULT_ENDPOINT_SUFFIX = "myhuaweicloud.com";
    private static final Pattern ENDPOINT_SUFFIX_PATTERN =
        Pattern.compile("^[a-z0-9-]{1,63}(\\.[a-z0-9-]{1,63}){1,5}$");
    private static final Pattern PROJECT_ID_PATTERN = Pattern.compile("^[0-9a-zA-Z_-]{0,64}$");
    private static final Pattern REGION_PATTERN = Pattern.compile("^[a-z0-9-]{4,60}$");

    static HuaweiCloudConnectionSettings of(ComponentConnection connection) {
        Map<String, ?> parameters = connection.getParameters();

        String endpointSuffix = text(parameters, ENDPOINT_SUFFIX);

        return new HuaweiCloudConnectionSettings(
            text(parameters, ACCESS_KEY_ID), text(parameters, SECRET_ACCESS_KEY), text(parameters, REGION),
            text(parameters, PROJECT_ID), endpointSuffix.isEmpty() ? DEFAULT_ENDPOINT_SUFFIX : endpointSuffix);
    }

    URI containerEndpoint() {
        return URI.create("https://cci.%s.%s".formatted(region, endpointSuffix));
    }

    URI storageEndpoint() {
        return URI.create("https://obs.%s.%s".formatted(region, endpointSuffix));
    }

    void validate() {
        if (accessKeyId.isEmpty() || secretAccessKey.isEmpty()) {
            throw new IllegalArgumentException(
                "The huaweiCloud connection needs an access key ID and its secret access key");
        }

        check(REGION_PATTERN, region, "region, such as eu-west-101");
        check(PROJECT_ID_PATTERN, projectId, "project ID");
        check(ENDPOINT_SUFFIX_PATTERN, endpointSuffix, "endpoint suffix, such as myhuaweicloud.com");
    }

    @Override
    public String toString() {
        return ("HuaweiCloudConnectionSettings[accessKeyId=***, secretAccessKey=***, region=%s, projectId=%s, " +
            "endpointSuffix=%s]").formatted(region, projectId, endpointSuffix);
    }

    private static void check(Pattern pattern, String value, String label) {
        if (!pattern.matcher(value)
            .matches()) {

            throw new IllegalArgumentException("The huaweiCloud connection needs a valid %s".formatted(label));
        }
    }

    private static String text(Map<String, ?> parameters, String name) {
        Object value = parameters.get(name);

        return value == null ? "" : value.toString()
            .trim();
    }
}
