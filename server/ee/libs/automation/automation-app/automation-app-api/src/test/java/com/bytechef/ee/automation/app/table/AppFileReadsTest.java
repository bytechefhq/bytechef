/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.table;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIOException;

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
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import java.io.IOException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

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
    private final RecordingLimiter recordingLimiter = new RecordingLimiter();

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testCountsAReadForThePersonAndTheInstance() {
        setPrincipal(new AppUser(5L, "ana"));

        assertThat(AppFileReads.read(recordingLimiter, () -> "file")).isEqualTo("file");
        assertThat(recordingLimiter.readers).containsExactly(new DataTableFileReader("000042", "ana", 11L));
    }

    @Test
    void testCountsAReadOfAVisitorWithoutALogin() {
        setPrincipal(null);

        AppFileReads.read(recordingLimiter, () -> "file");

        assertThat(recordingLimiter.readers).containsExactly(new DataTableFileReader("000042", null, 11L));
    }

    @Test
    void testRefusesACallerThatIsNoApp() {
        assertThatExceptionOfType(AccessDeniedException.class)
            .isThrownBy(() -> AppFileReads.read(recordingLimiter, () -> "file"));

        assertThat(recordingLimiter.readers).isEmpty();
    }

    @Test
    void testAFullLimitIsALimitOfTheApp() {
        setPrincipal(null);

        DataTableFileReadLimiter fullLimiter = new DataTableFileReadLimiter() {

            @Override
            public <T> T read(DataTableFileReader reader, Supplier<T> supplier) {
                throw new DataTableFileReadLimitExceededException(17);
            }
        };

        assertThatExceptionOfType(AppCallLimitExceededException.class)
            .isThrownBy(() -> AppFileReads.read(fullLimiter, () -> "file"))
            .withMessage("Too many files are being opened. Try again in a moment.")
            .satisfies(exception -> assertThat(exception.getRetryAfterSeconds()).isEqualTo(17));
    }

    @Test
    void testSendsHeadersAndBytesWhileThePlaceIsHeld() throws IOException {
        setPrincipal(null);

        List<Boolean> placeHeld = new ArrayList<>();
        MockHttpServletResponse httpServletResponse = new MockHttpServletResponse() {

            @Override
            public ServletOutputStream getOutputStream() {
                placeHeld.add(recordingLimiter.placeHeld);

                return super.getOutputStream();
            }
        };

        AppFileReads.send(
            recordingLimiter, dataTableFileContentWriter, () -> {
                placeHeld.add(recordingLimiter.placeHeld);

                return createFile();
            }, httpServletResponse);

        assertThat(placeHeld).containsExactly(true, true);
        assertThat(httpServletResponse.getContentAsByteArray()).isEqualTo(CONTENT);
        assertThat(httpServletResponse.getHeaders("Content-Type")).containsExactly("image/png");
        assertThat(httpServletResponse.getHeaders("Content-Length")).containsExactly("3");
        assertThat(httpServletResponse.getHeaders("Cache-Control")).containsExactly("no-store");
        assertThat(httpServletResponse.getHeaders("X-Content-Type-Options")).containsExactly("nosniff");
    }

    @Test
    void testAReaderWhoHungUpIsAnIOException() {
        setPrincipal(null);

        IOException ioException = new IOException("The reader hung up");
        MockHttpServletResponse httpServletResponse = new MockHttpServletResponse() {

            @Override
            public ServletOutputStream getOutputStream() {
                return new FailingServletOutputStream(ioException);
            }
        };

        assertThatIOException()
            .isThrownBy(
                () -> AppFileReads.send(
                    recordingLimiter, dataTableFileContentWriter, AppFileReadsTest::createFile, httpServletResponse))
            .isSameAs(ioException);
    }

    private static DataTableFileContent createFile() {
        return new DataTableFileContent(new DataTableFileInfo(3, "cat.png", "image/png", 3, true), CONTENT);
    }

    private static void setPrincipal(@Nullable AppUser appUser) {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated(
                new AppPrincipal("000042", 1L, 11L, 7L, Environment.PRODUCTION, appUser), null, List.of()));

        SecurityContextHolder.setContext(securityContext);
    }

    private static final class FailingServletOutputStream extends ServletOutputStream {

        private final IOException ioException;

        private FailingServletOutputStream(IOException ioException) {
            this.ioException = ioException;
        }

        @Override
        public boolean isReady() {
            return true;
        }

        @Override
        public void setWriteListener(WriteListener writeListener) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void write(int value) throws IOException {
            throw ioException;
        }
    }

    private static final class RecordingLimiter implements DataTableFileReadLimiter {

        private boolean placeHeld;
        private final List<DataTableFileReader> readers = new ArrayList<>();

        @Override
        public <T> T read(DataTableFileReader reader, Supplier<T> supplier) {
            readers.add(reader);

            placeHeld = true;

            try {
                return supplier.get();
            } finally {
                placeHeld = false;
            }
        }
    }
}
