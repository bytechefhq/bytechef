/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.message.broker.aws;

import static org.assertj.core.api.Assertions.assertThat;
import static org.testcontainers.containers.localstack.LocalStackContainer.Service.SQS;

import com.bytechef.message.Retryable;
import com.bytechef.message.route.MessageRoute;
import io.awspring.cloud.sqs.operations.SqsTemplate;
import java.time.Duration;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.testcontainers.containers.localstack.LocalStackContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Testcontainers
class AwsMessageBrokerIntTest {

    private static final MessageRoute MESSAGE_ROUTE = new TestMessageRoute();
    private static final String QUEUE_NAME = "test-route";
    private static final Duration RECEIVE_TIMEOUT = Duration.ofSeconds(10);

    @Container
    private static final LocalStackContainer LOCAL_STACK_CONTAINER = new LocalStackContainer(
        DockerImageName.parse("localstack/localstack:3.0"))
            .waitingFor(Wait.forHttp("/_localstack/health")
                .forPort(4566));

    private AwsMessageBroker awsMessageBroker;
    private SqsAsyncClient sqsAsyncClient;
    private SqsTemplate sqsTemplate;

    @BeforeEach
    void beforeEach() {
        AwsBasicCredentials awsBasicCredentials = AwsBasicCredentials.create(
            LOCAL_STACK_CONTAINER.getAccessKey(), LOCAL_STACK_CONTAINER.getSecretKey());

        sqsAsyncClient = SqsAsyncClient.builder()
            .credentialsProvider(StaticCredentialsProvider.create(awsBasicCredentials))
            .endpointOverride(LOCAL_STACK_CONTAINER.getEndpointOverride(SQS))
            .region(Region.of(LOCAL_STACK_CONTAINER.getRegion()))
            .build();

        sqsAsyncClient.createQueue(builder -> builder.queueName(QUEUE_NAME))
            .join();

        sqsTemplate = SqsTemplate.newTemplate(sqsAsyncClient);

        awsMessageBroker = new AwsMessageBroker(sqsTemplate, null);
    }

    @AfterEach
    void afterEach() {
        sqsAsyncClient.close();
    }

    @Test
    void testRetryIsDeliveredAfterItsDelay() {
        long startNanos = System.nanoTime();

        awsMessageBroker.send(MESSAGE_ROUTE, new TestMessage("retry", 2500));

        assertThat(receive()).isEqualTo(new TestMessage("retry", 2500));
        assertThat(Duration.ofNanos(System.nanoTime() - startNanos)).isGreaterThanOrEqualTo(Duration.ofMillis(2500));
    }

    @Test
    void testLongDelayDoesNotHoldUpOtherMessages() {
        awsMessageBroker.send(MESSAGE_ROUTE, new TestMessage("long", 6000));
        awsMessageBroker.send(MESSAGE_ROUTE, new TestMessage("short", 3000));
        awsMessageBroker.send(MESSAGE_ROUTE, new TestMessage("none", 0));

        assertThat(receive().name()).isEqualTo("none");
        assertThat(receive().name()).isEqualTo("short");
        assertThat(receive().name()).isEqualTo("long");
    }

    private TestMessage receive() {
        Optional<Message<TestMessage>> messageOptional = sqsTemplate.receive(
            from -> from.queue(QUEUE_NAME)
                .pollTimeout(RECEIVE_TIMEOUT),
            TestMessage.class);

        assertThat(messageOptional).isPresent();

        Message<TestMessage> message = messageOptional.get();

        return message.getPayload();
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
