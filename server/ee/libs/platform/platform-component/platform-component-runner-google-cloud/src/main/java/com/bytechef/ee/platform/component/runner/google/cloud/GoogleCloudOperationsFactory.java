/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.google.cloud;

/**
 * @author Ivica Cardic
 * @version ee
 */
@FunctionalInterface
public interface GoogleCloudOperationsFactory {

    /**
     * @param region the region the regional Cloud Run API is called in
     */
    GoogleCloudOperations create(GoogleCloudConnectionSettings connectionSettings, String region);

    static GoogleCloudOperationsFactory api() {
        return ApiGoogleCloudOperations::new;
    }
}
