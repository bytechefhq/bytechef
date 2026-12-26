/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.io.IOException;
import java.io.InputStream;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
class AppFileBodyReader {

    private static final long BYTES_PER_MEGABYTE = 1024 * 1024;
    private static final int DEFAULT_BUFFER_SIZE = 8192;
    private static final int MAX_ARRAY_LENGTH = Integer.MAX_VALUE - 8;
    private static final Duration MAX_DURATION = Duration.ofMinutes(2);

    private static final Logger log = LoggerFactory.getLogger(AppFileBodyReader.class);

    private final Clock clock;

    AppFileBodyReader() {
        this(Clock.systemUTC());
    }

    AppFileBodyReader(Clock clock) {
        this.clock = clock;
    }

    static ConfigurationException newTooLargeException(long maxBytes) {
        String size = maxBytes > 0 && maxBytes % BYTES_PER_MEGABYTE == 0
            ? maxBytes / BYTES_PER_MEGABYTE + " MB" : maxBytes + " bytes";

        return new ConfigurationException("The file is larger than " + size, AppErrorType.APP_FILE_TOO_LARGE);
    }

    byte[] read(InputStream inputStream, long announcedLength, long maxBytes) {
        byte[] content;

        try {
            content = readContent(inputStream, announcedLength, maxBytes);
        } catch (IOException ioException) {
            Class<?> exceptionClass = ioException.getClass();

            log.info("The body of a file broke off: {}", exceptionClass.getName());

            throw newNotReceivedException();
        }

        if (content.length < announcedLength) {
            throw newNotReceivedException();
        }

        if (content.length == 0) {
            throw new ConfigurationException("The file is empty", AppErrorType.APP_FILE_EMPTY);
        }

        return content;
    }

    private void checkDuration(Instant start) {
        Duration duration = Duration.between(start, clock.instant());

        if (duration.compareTo(MAX_DURATION) > 0) {
            log.info("The body of a file took longer than {}", MAX_DURATION);

            throw newNotReceivedException();
        }
    }

    private static ConfigurationException newNotReceivedException() {
        return new ConfigurationException(
            "The file was not received completely. Please try again.", AppErrorType.APP_FILE_NOT_RECEIVED);
    }

    private byte[] readContent(InputStream inputStream, long announcedLength, long maxBytes) throws IOException {
        Instant start = clock.instant();
        int maxLength = (int) Math.min(maxBytes, MAX_ARRAY_LENGTH);

        boolean announced = announcedLength > 0 && announcedLength <= maxLength;

        byte[] buffer = new byte[announced ? (int) announcedLength : Math.min(DEFAULT_BUFFER_SIZE, maxLength)];
        int length = 0;

        while (true) {
            if (length < buffer.length) {
                int count = inputStream.read(buffer, length, buffer.length - length);

                checkDuration(start);

                if (count == -1) {
                    return Arrays.copyOf(buffer, length);
                }

                length += count;
            } else {
                int value = inputStream.read();

                checkDuration(start);

                if (value == -1) {
                    return buffer;
                }

                if (length == maxLength) {
                    throw newTooLargeException(maxBytes);
                }

                buffer = Arrays.copyOf(
                    buffer, (int) Math.min(maxLength, Math.max(DEFAULT_BUFFER_SIZE, 2L * buffer.length)));

                buffer[length++] = (byte) value;
            }
        }
    }
}
