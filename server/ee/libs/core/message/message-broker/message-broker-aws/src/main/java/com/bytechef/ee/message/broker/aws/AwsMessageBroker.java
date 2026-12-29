/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.message.broker.aws;

import com.bytechef.message.Retryable;
import com.bytechef.message.broker.MessageBroker;
import com.bytechef.message.route.MessageRoute;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.awspring.cloud.sqs.operations.SqsSendOptions;
import io.awspring.cloud.sqs.operations.SqsTemplate;
import org.jspecify.annotations.Nullable;

/**
 * Sends messages through AWS SQS. SQS keeps a message with a retry delay hidden from the listeners until the delay has
 * passed.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public class AwsMessageBroker implements MessageBroker {

    /**
     * The longest delay SQS accepts for a message, 15 minutes.
     */
    private static final int MAX_DELAY_SECONDS = 900;

    private final @Nullable RedisControlSender redisControlSender;
    private final SqsTemplate sqsTemplate;

    @SuppressFBWarnings({
        "EI", "EI2"
    })
    public AwsMessageBroker(SqsTemplate sqsTemplate, @Nullable RedisControlSender redisControlSender) {
        this.sqsTemplate = sqsTemplate;
        this.redisControlSender = redisControlSender;
    }

    @Override
    public void send(MessageRoute route, Object message) {
        String routeName = route.getName();

        if (redisControlSender != null && route.isControlExchange()) {
            redisControlSender.send(routeName, message);

            return;
        }

        String modifiedRoute = routeName.replace(".", "-");

        sqsTemplate.sendAsync(to -> {
            SqsSendOptions<Object> queue = to.queue(modifiedRoute);

            queue.payload(message);

            if (message instanceof Retryable retryable) {
                int delaySeconds = toDelaySeconds(retryable.getRetryDelayMillis());

                if (delaySeconds > 0) {
                    queue.delaySeconds(delaySeconds);
                }
            }
        });
    }

    /**
     * SQS accepts whole seconds only. The delay is rounded up so that a retry never runs before its delay has passed.
     */
    private static int toDelaySeconds(long delayMillis) {
        return (int) Math.min(Math.ceilDiv(delayMillis, 1000L), MAX_DELAY_SECONDS);
    }
}
