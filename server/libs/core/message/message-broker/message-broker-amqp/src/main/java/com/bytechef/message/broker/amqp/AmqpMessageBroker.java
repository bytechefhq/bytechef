/*
 * Copyright 2016-2020 the original author or authors.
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
 *
 * Modifications copyright (C) 2025 ByteChef
 */

package com.bytechef.message.broker.amqp;

import com.bytechef.message.Prioritizable;
import com.bytechef.message.Retryable;
import com.bytechef.message.broker.MessageBroker;
import com.bytechef.message.route.MessageRoute;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitOperations;
import org.springframework.util.Assert;

/**
 * Sends messages through RabbitMQ. A message with a retry delay first waits in a delay queue, a queue without consumers
 * whose messages expire after the delay and are then dead-lettered to the exchange and the route they were sent to.
 * This works on every supported RabbitMQ version without a plugin, and leaves the queues of the routes as they are.
 *
 * @author Arik Cohen
 * @author Ivica Cardic
 */
public class AmqpMessageBroker implements MessageBroker {

    /**
     * How long an unused delay queue outlives its delay. The queue is redeclared, which renews its lease, before each
     * message, so it never expires while it still holds one.
     */
    static final long DELAY_QUEUE_EXPIRY_MARGIN_MILLIS = 60_000;

    /**
     * RabbitMQ rejects a queue whose expiry does not fit in 32 bits, about 49 days.
     */
    static final long MAX_DELAY_MILLIS = 4_294_967_295L - DELAY_QUEUE_EXPIRY_MARGIN_MILLIS;

    private static final Logger log = LoggerFactory.getLogger(AmqpMessageBroker.class);

    private static final String DEFAULT_EXCHANGE = "";

    private final RabbitOperations rabbitOperations;

    @SuppressFBWarnings("EI2")
    public AmqpMessageBroker(RabbitOperations rabbitOperations) {
        this.rabbitOperations = rabbitOperations;
    }

    @Override
    public void send(MessageRoute messageRoute, Object message) {
        Assert.notNull(messageRoute, "'messageRoute' must not be null");

        if (message instanceof Retryable retryable) {
            long delayMillis = Math.min(retryable.getRetryDelayMillis(), MAX_DELAY_MILLIS);

            if (delayMillis > 0) {
                String delayQueueName = messageRoute.getName() + ".delay." + delayMillis;

                if (declareDelayQueue(delayQueueName, messageRoute, delayMillis)) {
                    send(DEFAULT_EXCHANGE, delayQueueName, message);

                    return;
                }
            }
        }

        MessageRoute.Exchange exchange = messageRoute.getExchange();

        send(exchange.toString(), messageRoute.getName(), message);
    }

    private void send(String exchangeName, String routingKey, Object message) {
        rabbitOperations.convertAndSend(
            exchangeName, routingKey, message,
            amqpMessage -> {
                if (message instanceof Prioritizable prioritizable) {
                    MessageProperties messageProperties = amqpMessage.getMessageProperties();

                    messageProperties.setPriority(prioritizable.getPriority());
                }

                return amqpMessage;
            });
    }

    /**
     * Declares the queue on a plain channel because <code>RabbitAdmin</code> would remember it and declare it again on
     * every reconnect. All messages of a queue have the same delay, since RabbitMQ expires messages only at the head of
     * a queue and a long delay would hold up the shorter ones behind it.
     *
     * @return false if RabbitMQ refuses the queue, for example because the user may not create it
     */
    private boolean declareDelayQueue(String delayQueueName, MessageRoute messageRoute, long delayMillis) {
        MessageRoute.Exchange exchange = messageRoute.getExchange();

        // A quorum queue does not renew its lease when it is redeclared, so the type must not depend on the default
        // queue type of the virtual host.

        Map<String, Object> arguments = Map.of(
            "x-dead-letter-exchange", exchange.toString(),
            "x-dead-letter-routing-key", messageRoute.getName(),
            "x-expires", delayMillis + DELAY_QUEUE_EXPIRY_MARGIN_MILLIS,
            "x-message-ttl", delayMillis,
            "x-queue-type", "classic");

        try {
            rabbitOperations.execute(channel -> channel.queueDeclare(delayQueueName, true, false, false, arguments));

            return true;
        } catch (AmqpException exception) {
            log.warn(
                "Unable to declare the delay queue {}; sending the message without its delay of {} ms", delayQueueName,
                delayMillis, exception);

            return false;
        }
    }
}
