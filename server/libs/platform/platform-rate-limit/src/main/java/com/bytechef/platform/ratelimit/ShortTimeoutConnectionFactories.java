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

package com.bytechef.platform.ratelimit;

import io.lettuce.core.ClientOptions;
import io.lettuce.core.ReadFrom;
import io.lettuce.core.SocketOptions;
import io.lettuce.core.SslVerifyMode;
import io.lettuce.core.resource.ClientResources;
import java.time.Duration;
import java.util.Optional;
import org.springframework.beans.DirectFieldAccessor;
import org.springframework.data.redis.connection.RedisConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.connection.lettuce.RedisCredentialsProviderFactory;

/**
 * @author Ivica Cardic
 */
final class ShortTimeoutConnectionFactories {

    private static final Duration COMMAND_TIMEOUT = Duration.ofMillis(250);
    private static final Duration CONNECT_TIMEOUT = Duration.ofMillis(500);

    private ShortTimeoutConnectionFactories() {
    }

    static LettuceConnectionFactory create(LettuceConnectionFactory lettuceConnectionFactory) {
        LettuceConnectionFactory shortTimeoutConnectionFactory = new LettuceConnectionFactory(
            getRedisConfiguration(lettuceConnectionFactory),
            new ShortTimeoutClientConfiguration(lettuceConnectionFactory.getClientConfiguration()));

        shortTimeoutConnectionFactory.afterPropertiesSet();

        return shortTimeoutConnectionFactory;
    }

    private static RedisConfiguration getRedisConfiguration(LettuceConnectionFactory lettuceConnectionFactory) {
        DirectFieldAccessor directFieldAccessor = new DirectFieldAccessor(lettuceConnectionFactory);

        if (directFieldAccessor.getPropertyValue("configuration") instanceof RedisConfiguration redisConfiguration) {
            return redisConfiguration;
        }

        throw new IllegalStateException("The Redis connection has no configuration that request limits can use");
    }

    private record ShortTimeoutClientConfiguration(LettuceClientConfiguration lettuceClientConfiguration)
        implements LettuceClientConfiguration {

        @Override
        public Optional<String> getClientName() {
            return lettuceClientConfiguration.getClientName();
        }

        @Override
        public Optional<ClientOptions> getClientOptions() {
            ClientOptions clientOptions = lettuceClientConfiguration.getClientOptions()
                .orElseGet(ClientOptions::create);

            SocketOptions socketOptions = clientOptions.getSocketOptions();

            return Optional.of(
                clientOptions.mutate()
                    .disconnectedBehavior(ClientOptions.DisconnectedBehavior.REJECT_COMMANDS)
                    .socketOptions(
                        socketOptions.mutate()
                            .connectTimeout(CONNECT_TIMEOUT)
                            .build())
                    .build());
        }

        @Override
        public Optional<ClientResources> getClientResources() {
            return lettuceClientConfiguration.getClientResources();
        }

        @Override
        public Duration getCommandTimeout() {
            return COMMAND_TIMEOUT;
        }

        @Override
        public Optional<ReadFrom> getReadFrom() {
            return lettuceClientConfiguration.getReadFrom();
        }

        @Override
        public Optional<RedisCredentialsProviderFactory> getRedisCredentialsProviderFactory() {
            return lettuceClientConfiguration.getRedisCredentialsProviderFactory();
        }

        @Override
        public Duration getShutdownQuietPeriod() {
            return lettuceClientConfiguration.getShutdownQuietPeriod();
        }

        @Override
        public Duration getShutdownTimeout() {
            return lettuceClientConfiguration.getShutdownTimeout();
        }

        @Override
        public SslVerifyMode getVerifyMode() {
            return lettuceClientConfiguration.getVerifyMode();
        }

        @Override
        public boolean isStartTls() {
            return lettuceClientConfiguration.isStartTls();
        }

        @Override
        public boolean isUseSsl() {
            return lettuceClientConfiguration.isUseSsl();
        }

        @Override
        public boolean isVerifyPeer() {
            return lettuceClientConfiguration.isVerifyPeer();
        }
    }
}
