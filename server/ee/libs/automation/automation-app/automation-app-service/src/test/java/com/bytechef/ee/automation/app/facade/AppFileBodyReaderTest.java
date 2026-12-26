/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.exception.ConfigurationException;
import java.io.IOException;
import java.io.InputStream;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppFileBodyReaderTest {

    private static final long MEGABYTE = 1024 * 1024;
    private static final String NOT_RECEIVED_MESSAGE = "The file was not received completely. Please try again.";

    private final Clock clock = mock(Clock.class);
    private final AppFileBodyReader appFileBodyReader = new AppFileBodyReader(clock);
    private Instant now = Instant.parse("2026-12-26T10:00:00Z");

    @BeforeEach
    void beforeEach() {
        when(clock.instant()).thenAnswer(invocation -> now);
    }

    @ParameterizedTest
    @CsvSource({
        "1, -1", "1, 1", "8192, -1", "8193, -1", "100000, -1", "100000, 100000", "100000, 7", "300000, -1",
        "300000, 300000", "299999, 299999"
    })
    void testReadsABodyUpToTheLimit(int length, long announcedLength) {
        byte[] content = newContent(length);

        assertThat(appFileBodyReader.read(new Body(content, 1000), announcedLength, 300_000)).isEqualTo(content);
        assertThat(appFileBodyReader.read(new Body(content, 1_000_000), announcedLength, 300_000)).isEqualTo(content);
    }

    @ParameterizedTest
    @ValueSource(longs = {
        -1, 0, 5, 299_999, 300_000, 300_001, Long.MAX_VALUE
    })
    void testRefusesOneByteOverTheLimitAndReadsNoFurther(long announcedLength) {
        try (Body body = new Body(newContent(400_000), 1000)) {
            assertRefused(
                () -> appFileBodyReader.read(body, announcedLength, 300_000), AppErrorType.APP_FILE_TOO_LARGE,
                "The file is larger than 300000 bytes");

            assertThat(body.position).isEqualTo(300_001);
        }
    }

    @Test
    void testTheLimitIsNamedInMegabytes() {
        assertRefused(
            () -> appFileBodyReader.read(new Body(newContent((int) (2 * MEGABYTE) + 1), 100_000), -1, 2 * MEGABYTE),
            AppErrorType.APP_FILE_TOO_LARGE, "The file is larger than 2 MB");
    }

    @ParameterizedTest
    @ValueSource(longs = {
        -1, 0
    })
    void testRefusesAnEmptyBody(long announcedLength) {
        assertRefused(
            () -> appFileBodyReader.read(new Body(new byte[0], 10), announcedLength, 10), AppErrorType.APP_FILE_EMPTY,
            "The file is empty");
    }

    @ParameterizedTest
    @ValueSource(ints = {
        0, 5, 9
    })
    void testRefusesABodyThatEndsBeforeItsAnnouncedLength(int length) {
        assertRefused(
            () -> appFileBodyReader.read(new Body(newContent(length), 3), 10, 10), AppErrorType.APP_FILE_NOT_RECEIVED,
            NOT_RECEIVED_MESSAGE);
    }

    @ParameterizedTest
    @ValueSource(longs = {
        -1, 10
    })
    void testRefusesABrokenBody(long announcedLength) throws IOException {
        try (InputStream inputStream = new InputStream() {

            private int count;

            @Override
            public int read() throws IOException {
                if (count++ == 5) {
                    throw new IOException("secret of the connection");
                }

                return 1;
            }

            @Override
            public int read(byte[] bytes, int offset, int length) throws IOException {
                bytes[offset] = (byte) read();

                return 1;
            }
        }) {

            assertRefused(
                () -> appFileBodyReader.read(inputStream, announcedLength, 10), AppErrorType.APP_FILE_NOT_RECEIVED,
                NOT_RECEIVED_MESSAGE);
        }
    }

    @ParameterizedTest
    @ValueSource(longs = {
        -1, 10
    })
    void testRefusesABodyThatTakesLongerThanTwoMinutes(long announcedLength) {
        try (Body body = new Body(newContent(10), 1)) {
            body.afterRead = () -> now = now.plus(Duration.ofSeconds(24));

            assertRefused(
                () -> appFileBodyReader.read(body, announcedLength, 10), AppErrorType.APP_FILE_NOT_RECEIVED,
                NOT_RECEIVED_MESSAGE);

            assertThat(body.position).isEqualTo(6);
        }
    }

    @Test
    void testRefusesABodyWhoseEndComesTooLate() {
        try (Body body = new Body(newContent(1), 1)) {
            body.afterRead = () -> now = now.plus(Duration.ofSeconds(61));

            assertRefused(
                () -> appFileBodyReader.read(body, -1, 10), AppErrorType.APP_FILE_NOT_RECEIVED, NOT_RECEIVED_MESSAGE);
        }
    }

    @Test
    void testReadsABodyThatTakesExactlyTwoMinutes() {
        Body body = new Body(newContent(4), 1);

        body.afterRead = () -> now = now.plus(Duration.ofSeconds(24));

        assertThat(appFileBodyReader.read(body, -1, 10)).hasSize(4);
    }

    private static void assertRefused(ThrowingCallable throwingCallable, AppErrorType appErrorType, String message) {
        assertThatExceptionOfType(ConfigurationException.class)
            .isThrownBy(throwingCallable)
            .withMessage(message)
            .withNoCause()
            .extracting(ConfigurationException::getErrorKey)
            .isEqualTo(appErrorType.getErrorKey());
    }

    private static byte[] newContent(int length) {
        byte[] content = new byte[length];

        for (int index = 0; index < length; index++) {
            content[index] = (byte) (index % 251);
        }

        return content;
    }

    private static final class Body extends InputStream {

        private Runnable afterRead = () -> {};
        private final byte[] content;
        private final int maxCount;
        private int position;

        private Body(byte[] content, int maxCount) {
            this.content = content;
            this.maxCount = maxCount;
        }

        @Override
        public void close() {
            position = content.length;
        }

        @Override
        public int read() {
            int value = position == content.length ? -1 : content[position++] & 0xFF;

            afterRead.run();

            return value;
        }

        @Override
        public int read(byte[] bytes, int offset, int length) {
            int count = Math.min(Math.min(length, maxCount), content.length - position);

            if (count == 0) {
                afterRead.run();

                return -1;
            }

            System.arraycopy(content, position, bytes, offset, count);

            position += count;

            afterRead.run();

            return count;
        }
    }
}
