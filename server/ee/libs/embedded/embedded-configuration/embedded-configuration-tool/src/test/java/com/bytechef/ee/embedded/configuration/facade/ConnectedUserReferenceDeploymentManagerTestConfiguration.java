/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import static org.mockito.Mockito.mock;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@TestConfiguration
public class ConnectedUserReferenceDeploymentManagerTestConfiguration {

    @Bean
    ConnectedUserReferenceDeploymentManager connectedUserReferenceDeploymentManager() {
        return mock(ConnectedUserReferenceDeploymentManager.class);
    }
}
