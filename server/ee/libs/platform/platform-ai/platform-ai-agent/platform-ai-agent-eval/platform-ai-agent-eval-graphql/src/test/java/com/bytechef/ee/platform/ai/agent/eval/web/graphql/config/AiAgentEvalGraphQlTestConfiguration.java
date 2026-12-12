/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.web.graphql.config;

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
public class AiAgentEvalGraphQlTestConfiguration {

    @Bean
    RuntimeWiringConfigurer scalarWiringConfigurer() {
        return wiringBuilder -> wiringBuilder.scalar(GraphQLScalarTypes.longScalar())
            .scalar(GraphQLScalarTypes.mapScalar());
    }
}
