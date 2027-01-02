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

package com.bytechef.platform.data.table.file.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIOException;

import com.bytechef.platform.data.table.configuration.domain.DataTableFileContent;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileInfo;
import com.bytechef.platform.data.table.domain.DataTableFileReader;
import com.bytechef.platform.data.table.file.limit.DataTableFileReadLimiter;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * @author Ivica Cardic
 */
class DataTableFileResponsesTest {

    private static final byte[] CONTENT = {
        1, 2, 3
    };
    private static final DataTableFileReader READER = new DataTableFileReader("000042", "ana", 11L);

    private final DataTableFileContentWriter dataTableFileContentWriter = new DataTableFileContentWriter(
        Clock.systemUTC());
    private final RecordingLimiter recordingLimiter = new RecordingLimiter();

    @Test
    void testSendsHeadersAndBytesWhileThePlaceIsHeld() throws IOException {
        List<Boolean> placeHeld = new ArrayList<>();
        MockHttpServletResponse httpServletResponse = new MockHttpServletResponse() {

            @Override
            public ServletOutputStream getOutputStream() {
                placeHeld.add(recordingLimiter.placeHeld);

                return super.getOutputStream();
            }
        };

        DataTableFileResponses.send(
            READER, recordingLimiter, dataTableFileContentWriter, () -> {
                placeHeld.add(recordingLimiter.placeHeld);

                return createFile();
            }, httpServletResponse);

        assertThat(placeHeld).containsExactly(true, true);
        assertThat(recordingLimiter.readers).containsExactly(READER);
        assertThat(httpServletResponse.getContentAsByteArray()).isEqualTo(CONTENT);
        assertThat(httpServletResponse.getHeaders("Content-Type")).containsExactly("image/png");
        assertThat(httpServletResponse.getHeaders("Content-Length")).containsExactly("3");
        assertThat(httpServletResponse.getHeaders("Cache-Control")).containsExactly("no-store");
        assertThat(httpServletResponse.getHeaders("X-Content-Type-Options")).containsExactly("nosniff");
    }

    @Test
    void testAReaderWhoHungUpIsAnIOException() {
        IOException ioException = new IOException("The reader hung up");
        MockHttpServletResponse httpServletResponse = new MockHttpServletResponse() {

            @Override
            public ServletOutputStream getOutputStream() {
                return new FailingServletOutputStream(ioException);
            }
        };

        assertThatIOException()
            .isThrownBy(
                () -> DataTableFileResponses.send(
                    READER, recordingLimiter, dataTableFileContentWriter, DataTableFileResponsesTest::createFile,
                    httpServletResponse))
            .isSameAs(ioException);

        assertThat(recordingLimiter.placeHeld).isFalse();
    }

    @Test
    void testAFailedReadIsNoSendingException() {
        UncheckedIOException uncheckedIOException = new UncheckedIOException(new IOException("The storage failed"));
        MockHttpServletResponse httpServletResponse = new MockHttpServletResponse();

        assertThatExceptionOfType(UncheckedIOException.class)
            .isThrownBy(
                () -> DataTableFileResponses.send(
                    READER, recordingLimiter, dataTableFileContentWriter, () -> {
                        throw uncheckedIOException;
                    }, httpServletResponse))
            .isSameAs(uncheckedIOException);

        assertThat(httpServletResponse.getHeaderNames()).isEmpty();
    }

    private static DataTableFileContent createFile() {
        return new DataTableFileContent(new DataTableFileInfo(3, "cat.png", "image/png", 3, true), CONTENT);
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
