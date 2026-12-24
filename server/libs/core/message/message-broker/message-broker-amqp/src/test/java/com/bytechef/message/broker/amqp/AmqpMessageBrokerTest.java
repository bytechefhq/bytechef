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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.message.Retryable;
import com.bytechef.message.route.MessageRoute;
import com.rabbitmq.client.Channel;
import java.io.IOException;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.AmqpIOException;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.rabbit.core.ChannelCallback;
import org.springframework.amqp.rabbit.core.RabbitOperations;

/**
 * @author Ivica Cardic
 */
class AmqpMessageBrokerTest {

    private static final MessageRoute MESSAGE_ROUTE = new TestMessageRoute();

    private final Channel channel = mock(Channel.class);
    private final RabbitOperations rabbitOperations = mock(RabbitOperations.class);
    private final AmqpMessageBroker amqpMessageBroker = new AmqpMessageBroker(rabbitOperations);

    @BeforeEach
    void beforeEach() {
        when(rabbitOperations.execute(any())).thenAnswer(invocation -> {
            ChannelCallback<?> channelCallback = invocation.getArgument(0);

            return channelCallback.doInRabbit(channel);
        });
    }

    @Test
    void testSendWithRetryDelayGoesThroughADelayQueue() throws IOException {
        amqpMessageBroker.send(MESSAGE_ROUTE, retryable(5000));

        verify(channel).queueDeclare(
            "test.route.delay.5000", true, false, false,
            Map.of(
                "x-dead-letter-exchange", MessageRoute.Exchange.MESSAGE.toString(),
                "x-dead-letter-routing-key", "test.route",
                "x-expires", 65_000L,
                "x-message-ttl", 5000L,
                "x-queue-type", "classic"));

        verifySentTo("", "test.route.delay.5000");
    }

    @Test
    void testSendWithoutRetryDelayGoesStraightToTheRoute() throws IOException {
        amqpMessageBroker.send(MESSAGE_ROUTE, retryable(0));

        verify(channel, never()).queueDeclare(anyString(), anyBoolean(), anyBoolean(), anyBoolean(), anyMap());

        verifySentTo(MessageRoute.Exchange.MESSAGE.toString(), "test.route");
    }

    @Test
    void testSendLimitsTheRetryDelayToWhatRabbitMqAccepts() throws IOException {
        amqpMessageBroker.send(MESSAGE_ROUTE, retryable(Long.MAX_VALUE));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> argumentsArgumentCaptor = ArgumentCaptor.forClass(Map.class);

        verify(channel).queueDeclare(
            anyString(), anyBoolean(), anyBoolean(), anyBoolean(), argumentsArgumentCaptor.capture());

        assertThat(argumentsArgumentCaptor.getValue()).containsEntry("x-expires", 4_294_967_295L);
    }

    @Test
    void testSendGoesStraightToTheRouteWhenTheDelayQueueIsRefused() {
        doThrow(new AmqpIOException(new IOException("ACCESS_REFUSED"))).when(rabbitOperations)
            .execute(any());

        amqpMessageBroker.send(MESSAGE_ROUTE, retryable(5000));

        verifySentTo(MessageRoute.Exchange.MESSAGE.toString(), "test.route");
    }

    private void verifySentTo(String exchangeName, String routingKey) {
        verify(rabbitOperations).convertAndSend(
            eq(exchangeName), eq(routingKey), any(Object.class), any(MessagePostProcessor.class));
    }

    private static Retryable retryable(long retryDelayMillis) {
        Retryable retryable = mock(Retryable.class);

        when(retryable.getRetryDelayMillis()).thenReturn(retryDelayMillis);

        return retryable;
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
