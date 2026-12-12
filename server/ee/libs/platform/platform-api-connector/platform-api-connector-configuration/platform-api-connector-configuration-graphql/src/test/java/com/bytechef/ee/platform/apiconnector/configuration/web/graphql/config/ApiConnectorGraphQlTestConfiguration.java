/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.configuration.web.graphql.config;

import com.bytechef.ee.platform.apiconnector.configuration.facade.ApiConnectorFacade;
import com.bytechef.ee.platform.apiconnector.configuration.facade.ApiConnectorFacadeImpl;
import com.bytechef.ee.platform.apiconnector.configuration.service.ApiConnectorGenerationJobService;
import com.bytechef.ee.platform.apiconnector.configuration.service.ApiConnectorService;
import com.bytechef.platform.apiconnector.file.storage.ApiConnectorFileStorage;
import com.bytechef.test.config.graphql.GraphQLScalarTypes;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.graphql.execution.RuntimeWiringConfigurer;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ComponentScan("com.bytechef.graphql.error")
public class ApiConnectorGraphQlTestConfiguration {

    @Bean
    ApiConnectorFacade apiConnectorFacade(
        ApiConnectorFileStorage apiConnectorFileStorage,
        ApiConnectorGenerationJobService apiConnectorGenerationJobService,
        ApiConnectorService apiConnectorService) {

        return new ApiConnectorFacadeImpl(
            null, apiConnectorFileStorage, null, apiConnectorGenerationJobService, apiConnectorService);
    }

    @Bean
    RuntimeWiringConfigurer longScalarWiringConfigurer() {
        return wiringBuilder -> wiringBuilder.scalar(GraphQLScalarTypes.longScalar());
    }
}
