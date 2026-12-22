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

package com.bytechef.message.broker.amqp;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.message.Retryable;
import com.bytechef.message.route.MessageRoute;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * @author Ivica Cardic
 */
@Testcontainers
class AmqpMessageBrokerIntTest {

    private static final int AMQP_PORT = 5672;
    private static final String IMAGE = "rabbitmq:4.1.4-management-alpine";
    private static final MessageRoute MESSAGE_ROUTE = new TestMessageRoute();
    private static final long RECEIVE_TIMEOUT_MILLIS = 10_000;

    @Container
    private static final GenericContainer<?> RABBITMQ_CONTAINER = new GenericContainer<>(IMAGE)
        .withExposedPorts(AMQP_PORT)
        .waitingFor(Wait.forLogMessage(".*Server startup complete.*", 1));

    private AmqpMessageBroker amqpMessageBroker;
    private CachingConnectionFactory connectionFactory;
    private RabbitAdmin rabbitAdmin;
    private RabbitTemplate rabbitTemplate;

    @BeforeEach
    void beforeEach() {
        connectionFactory = new CachingConnectionFactory(
            RABBITMQ_CONTAINER.getHost(), RABBITMQ_CONTAINER.getMappedPort(AMQP_PORT));

        rabbitTemplate = new RabbitTemplate(connectionFactory);

        rabbitTemplate.setMessageConverter(new JacksonJsonMessageConverter("*"));

        rabbitAdmin = new RabbitAdmin(connectionFactory);

        // The queue of a route as installations already have it: a durable queue which dead-letters to the DLQ

        Queue queue = new Queue(
            MESSAGE_ROUTE.getName(), true, false, false,
            Map.of("x-dead-letter-exchange", "", "x-dead-letter-routing-key", "test.dlq"));
        DirectExchange exchange = new DirectExchange(MessageRoute.Exchange.MESSAGE.toString());

        rabbitAdmin.declareExchange(exchange);
        rabbitAdmin.declareQueue(queue);
        rabbitAdmin.declareBinding(
            BindingBuilder.bind(queue)
                .to(exchange)
                .with(MESSAGE_ROUTE.getName()));

        amqpMessageBroker = new AmqpMessageBroker(rabbitTemplate);
    }

    @AfterEach
    void afterEach() {
        rabbitAdmin.deleteQueue(MESSAGE_ROUTE.getName());

        connectionFactory.destroy();
    }

    @Test
    void testRetryIsDeliveredAfterItsDelay() {
        long startNanos = System.nanoTime();

        amqpMessageBroker.send(MESSAGE_ROUTE, new TestMessage("retry", 2000));

        assertThat(receive()).isEqualTo(new TestMessage("retry", 2000));
        assertThat(elapsedMillis(startNanos)).isGreaterThanOrEqualTo(2000);
    }

    @Test
    void testLongDelayDoesNotHoldUpOtherMessages() {
        amqpMessageBroker.send(MESSAGE_ROUTE, new TestMessage("long", 3000));
        amqpMessageBroker.send(MESSAGE_ROUTE, new TestMessage("short", 1000));
        amqpMessageBroker.send(MESSAGE_ROUTE, new TestMessage("none", 0));

        assertThat(receive().name()).isEqualTo("none");
        assertThat(receive().name()).isEqualTo("short");
        assertThat(receive().name()).isEqualTo("long");
    }

    @Test
    void testDelayQueueAcceptsTheLongestDelay() {
        amqpMessageBroker.send(MESSAGE_ROUTE, new TestMessage("longest", Long.MAX_VALUE));

        String delayQueueName = MESSAGE_ROUTE.getName() + ".delay." + AmqpMessageBroker.MAX_DELAY_MILLIS;

        assertThat(rabbitAdmin.getQueueInfo(delayQueueName)).isNotNull();

        rabbitAdmin.deleteQueue(delayQueueName);
    }

    @Test
    @SuppressFBWarnings("HARD_CODE_PASSWORD")
    void testRetryIsDeliveredWithoutDelayWhenTheUserMayNotCreateTheDelayQueue() throws Exception {
        rabbitmqctl("add_user", "restricted", "restricted");
        rabbitmqctl("set_permissions", "restricted", "^test\\.route$", ".*", ".*");

        CachingConnectionFactory restrictedConnectionFactory = new CachingConnectionFactory(
            RABBITMQ_CONTAINER.getHost(), RABBITMQ_CONTAINER.getMappedPort(AMQP_PORT));

        restrictedConnectionFactory.setUsername("restricted");
        restrictedConnectionFactory.setPassword("restricted");

        RabbitTemplate restrictedRabbitTemplate = new RabbitTemplate(restrictedConnectionFactory);

        restrictedRabbitTemplate.setMessageConverter(rabbitTemplate.getMessageConverter());

        try {
            new AmqpMessageBroker(restrictedRabbitTemplate).send(MESSAGE_ROUTE, new TestMessage("refused", 60_000));

            assertThat(receive().name()).isEqualTo("refused");
        } finally {
            restrictedConnectionFactory.destroy();
        }
    }

    private static void rabbitmqctl(String... arguments) throws Exception {
        String[] command = Stream.concat(Stream.of("rabbitmqctl"), Stream.of(arguments))
            .toArray(String[]::new);

        ExecResult execResult = RABBITMQ_CONTAINER.execInContainer(command);

        assertThat(execResult.getExitCode()).isZero();
    }

    private static long elapsedMillis(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }

    private TestMessage receive() {
        TestMessage testMessage = (TestMessage) rabbitTemplate.receiveAndConvert(
            MESSAGE_ROUTE.getName(), RECEIVE_TIMEOUT_MILLIS);

        assertThat(testMessage).isNotNull();

        return testMessage;
    }

    record TestMessage(String name, long retryDelayMillis) implements Retryable {

        @Override
        public int getMaxRetries() {
            return 1;
        }

        @Override
        public int getRetryAttempts() {
            return 1;
        }

        @Override
        public String getRetryDelay() {
            return "1s";
        }

        @Override
        public int getRetryDelayFactor() {
            return 1;
        }

        @Override
        public long getRetryDelayMillis() {
            return retryDelayMillis;
        }
    }

    private record TestMessageRoute() implements MessageRoute {

        @Override
        public Exchange getExchange() {
            return Exchange.MESSAGE;
        }

        @Override
        public String getName() {
            return "test.route";
        }
    }
}
