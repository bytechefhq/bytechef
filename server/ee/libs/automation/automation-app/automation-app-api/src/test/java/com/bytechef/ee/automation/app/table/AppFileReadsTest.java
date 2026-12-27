/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.table;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.bytechef.ee.automation.app.exception.AppCallLimitExceededException;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.AppUser;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileContent;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileInfo;
import com.bytechef.platform.data.table.domain.DataTableFileReader;
import com.bytechef.platform.data.table.exception.DataTableFileReadLimitExceededException;
import com.bytechef.platform.data.table.file.limit.DataTableFileReadLimiter;
import com.bytechef.platform.data.table.file.util.DataTableFileContentWriter;
import java.io.IOException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppFileReadsTest {

    private static final byte[] CONTENT = {
        1, 2, 3
    };

    private final DataTableFileContentWriter dataTableFileContentWriter = new DataTableFileContentWriter(
        Clock.systemUTC());
    private final MockHttpServletResponse httpServletResponse = new MockHttpServletResponse();
    private final RecordingLimiter recordingLimiter = new RecordingLimiter();

    @Test
    void testCountsAReadForThePersonAndTheInstance() throws IOException {
        AppFileReads.send(
            createPrincipal(new AppUser(5L, "ana")), recordingLimiter, dataTableFileContentWriter,
            AppFileReadsTest::createFile, httpServletResponse);

        assertThat(recordingLimiter.readers).containsExactly(new DataTableFileReader("000042", "ana", 11L));
        assertThat(httpServletResponse.getContentAsByteArray()).isEqualTo(CONTENT);
    }

    @Test
    void testCountsAReadOfAVisitorWithoutALogin() throws IOException {
        AppFileReads.send(
            createPrincipal(null), recordingLimiter, dataTableFileContentWriter, AppFileReadsTest::createFile,
            httpServletResponse);

        assertThat(recordingLimiter.readers).containsExactly(new DataTableFileReader("000042", null, 11L));
    }

    @Test
    void testAFullLimitIsALimitOfTheApp() {
        DataTableFileReadLimiter fullLimiter = new DataTableFileReadLimiter() {

            @Override
            public <T> T read(DataTableFileReader reader, Supplier<T> supplier) {
                throw new DataTableFileReadLimitExceededException(17);
            }
        };

        assertThatExceptionOfType(AppCallLimitExceededException.class)
            .isThrownBy(
                () -> AppFileReads.send(
                    createPrincipal(null), fullLimiter, dataTableFileContentWriter, AppFileReadsTest::createFile,
                    httpServletResponse))
            .withMessage("Too many files are being opened. Try again in a moment.")
            .satisfies(exception -> assertThat(exception.getRetryAfterSeconds()).isEqualTo(17));

        assertThat(httpServletResponse.getHeaderNames()).isEmpty();
    }

    private static DataTableFileContent createFile() {
        return new DataTableFileContent(new DataTableFileInfo(3, "cat.png", "image/png", 3, true), CONTENT);
    }

    private static AppPrincipal createPrincipal(@Nullable AppUser appUser) {
        return new AppPrincipal("000042", 1L, 11L, 7L, Environment.PRODUCTION, appUser);
    }

    private static final class RecordingLimiter implements DataTableFileReadLimiter {

        private final List<DataTableFileReader> readers = new ArrayList<>();

        @Override
        public <T> T read(DataTableFileReader reader, Supplier<T> supplier) {
            readers.add(reader);

            return supplier.get();
        }
    }
}
