/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.exception.ConfigurationException;
import java.io.IOException;
import java.io.InputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ByteChefAppCallRequestReaderTest {

    private static final int MAX_REQUEST_BYTES = 1000;

    @Test
    @Timeout(value = 10, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void testStopsReadingABodyThatDoesNotEnd() throws IOException {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.App app = applicationProperties.getApp();

        ApplicationProperties.App.BytechefHosting bytechefHosting = app.getBytechefHosting();

        bytechefHosting.setMaxRequestBytes(MAX_REQUEST_BYTES);

        ByteChefAppCallRequestReader byteChefAppCallRequestReader = new ByteChefAppCallRequestReader(
            applicationProperties, JsonMapper.shared());

        try (EndlessInputStream endlessInputStream = new EndlessInputStream()) {
            assertThatExceptionOfType(ConfigurationException.class)
                .isThrownBy(() -> byteChefAppCallRequestReader.read(endlessInputStream))
                .satisfies(
                    exception -> assertThat(exception.getErrorKey())
                        .isEqualTo(AppErrorType.APP_CALL_TOO_LARGE.getErrorKey()));

            assertThat(endlessInputStream.byteCount).isEqualTo(MAX_REQUEST_BYTES + 1);
        }
    }

    private static final class EndlessInputStream extends InputStream {

        private static final long MAX_BYTE_COUNT = 100_000_000;

        private long byteCount;

        @Override
        public int read() {
            if (byteCount == MAX_BYTE_COUNT) {
                return -1;
            }

            byteCount++;

            return ' ';
        }
    }
}
