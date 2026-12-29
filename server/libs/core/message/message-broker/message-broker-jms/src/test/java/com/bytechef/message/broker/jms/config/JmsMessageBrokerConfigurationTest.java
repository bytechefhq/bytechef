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

package com.bytechef.message.broker.jms.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import jakarta.jms.JMSException;
import jakarta.jms.TextMessage;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.springframework.jms.support.converter.MessageConversionException;
import org.springframework.jms.support.converter.MessageConverter;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
class JmsMessageBrokerConfigurationTest {

    private final MessageConverter messageConverter = new JmsMessageBrokerConfiguration()
        .jacksonJmsMessageConverter(JsonMapper.builder()
            .build());

    @Test
    void testResolvesAllowlistedMessageType() throws JMSException {
        TextMessage message = createMessage(TestEvent.class.getName());

        assertThat(messageConverter.fromMessage(message)).isEqualTo(new TestEvent("test"));
    }

    @Test
    void testRefusesMessageTypeOutsideTheAllowlist() throws JMSException {
        TextMessage message = createMessage(TreeMap.class.getName());

        assertThatThrownBy(() -> messageConverter.fromMessage(message))
            .isInstanceOf(MessageConversionException.class)
            .hasMessageContaining("outside the allowlisted package");
    }

    private static TextMessage createMessage(String type) throws JMSException {
        TextMessage message = mock(TextMessage.class);

        when(message.getStringProperty("_type")).thenReturn(type);
        when(message.getText()).thenReturn("{\"name\":\"test\"}");

        return message;
    }

    record TestEvent(String name) {
    }
}
