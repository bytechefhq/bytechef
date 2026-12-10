/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.test.config.testcontainers;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

/**
 * @author Ivica Cardic
 */
@TestConfiguration(proxyBeanMethods = false)
public class RabbitMqContainerConfiguration {

    private static final int AMQP_PORT = 5672;

    @Bean
    public GenericContainer<?> rabbitMqContainer() {
        return new GenericContainer<>("rabbitmq:4.1.4-management-alpine")
            .withExposedPorts(AMQP_PORT)
            .waitingFor(Wait.forLogMessage(".*Server startup complete.*", 1));
    }

    @Bean
    public DynamicPropertyRegistrar rabbitMqPropertyRegistrar(GenericContainer<?> rabbitMqContainer) {
        return registry -> {
            registry.add("spring.rabbitmq.host", rabbitMqContainer::getHost);
            registry.add("spring.rabbitmq.port", () -> rabbitMqContainer.getMappedPort(AMQP_PORT));
        };
    }
}
