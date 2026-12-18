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

package com.bytechef.ai.copilot.repository.converter;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.postgresql.util.PGobject;
import org.slf4j.LoggerFactory;
import org.springframework.data.convert.CustomConversions;
import org.springframework.data.jdbc.core.convert.JdbcCustomConversions;
import org.springframework.data.jdbc.core.dialect.JdbcPostgresDialect;

/**
 * @author Ivica Cardic
 */
class PGobjectJdbcCustomConversionsTest {

    private final ListAppender<ILoggingEvent> listAppender = new ListAppender<>();

    @BeforeEach
    void beforeEach() {
        listAppender.start();

        Logger customConversionsLogger = getCustomConversionsLogger();

        customConversionsLogger.addAppender(listAppender);
    }

    @AfterEach
    void afterEach() {
        Logger customConversionsLogger = getCustomConversionsLogger();

        customConversionsLogger.detachAppender(listAppender);
    }

    @Test
    void testCreateRegistersPGobjectConvertersWithoutWarnings() {
        JdbcCustomConversions jdbcCustomConversions = PGobjectJdbcCustomConversions.create(
            JdbcPostgresDialect.INSTANCE,
            List.of(new ListDoubleToPGObjectConverter(), new PGObjectToListDoubleConverter()));

        List<ILoggingEvent> warnings = listAppender.list.stream()
            .filter(loggingEvent -> loggingEvent.getLevel() == Level.WARN)
            .toList();

        assertThat(warnings).isEmpty();
        assertThat(jdbcCustomConversions.isSimpleType(PGobject.class)).isTrue();
        assertThat(jdbcCustomConversions.getCustomWriteTarget(List.class)).contains(PGobject.class);
        assertThat(jdbcCustomConversions.hasCustomReadTarget(PGobject.class, List.class)).isTrue();
    }

    @Test
    void testDefaultConversionsWarnAboutPGobjectConverters() {
        new JdbcCustomConversions(List.of(new ListDoubleToPGObjectConverter(), new PGObjectToListDoubleConverter()));

        List<ILoggingEvent> warnings = listAppender.list.stream()
            .filter(loggingEvent -> loggingEvent.getLevel() == Level.WARN)
            .toList();

        assertThat(warnings).isNotEmpty();
    }

    private static Logger getCustomConversionsLogger() {
        return (Logger) LoggerFactory.getLogger(CustomConversions.class);
    }
}
