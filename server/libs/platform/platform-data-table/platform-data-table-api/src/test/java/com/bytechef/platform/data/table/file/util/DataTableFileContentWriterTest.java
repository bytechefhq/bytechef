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

import com.bytechef.platform.data.table.exception.DataTableFileNotSentException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class DataTableFileContentWriterTest {

    private final MutableClock clock = new MutableClock();
    private final DataTableFileContentWriter dataTableFileContentWriter = new DataTableFileContentWriter(clock);

    @Test
    void testWritesTheContentInPieces() throws IOException {
        byte[] content = createContent(20_000);

        SlowOutputStream outputStream = new SlowOutputStream(Duration.ZERO);

        dataTableFileContentWriter.write(content, outputStream);

        assertThat(outputStream.toByteArray()).isEqualTo(content);
        assertThat(outputStream.lengths).containsExactly(8192, 8192, 3616);
        assertThat(outputStream.flushed).isTrue();
        assertThat(outputStream.closed).isFalse();
    }

    @Test
    void testStopsAfterTwoMinutes() {
        SlowOutputStream outputStream = new SlowOutputStream(Duration.ofSeconds(61));

        assertThatExceptionOfType(DataTableFileNotSentException.class)
            .isThrownBy(() -> dataTableFileContentWriter.write(createContent(40_000), outputStream));

        assertThat(outputStream.lengths).containsExactly(8192, 8192);
        assertThat(outputStream.closed).isTrue();
    }

    @Test
    void testExactlyTwoMinutesAreAllowed() throws IOException {
        SlowOutputStream outputStream = new SlowOutputStream(Duration.ofMinutes(1));

        dataTableFileContentWriter.write(createContent(3 * 8192), outputStream);

        assertThat(outputStream.lengths).hasSize(3);
    }

    @Test
    void testContentThatIsAlreadyWrittenIsNoFailure() throws IOException {
        SlowOutputStream outputStream = new SlowOutputStream(Duration.ofMinutes(3));

        dataTableFileContentWriter.write(createContent(8192), outputStream);

        assertThat(outputStream.lengths).containsExactly(8192);
        assertThat(outputStream.flushed).isTrue();
    }

    private static byte[] createContent(int length) {
        byte[] content = new byte[length];

        for (int index = 0; index < length; index++) {
            content[index] = (byte) (index % 251);
        }

        return content;
    }

    private static final class MutableClock extends Clock {

        private volatile Instant instant = Instant.parse("2026-12-26T10:00:00Z");

        private void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Instant instant() {
            return instant;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }

    private final class SlowOutputStream extends ByteArrayOutputStream {

        private boolean closed;
        private final Duration duration;
        private boolean flushed;
        private final List<Integer> lengths = new ArrayList<>();

        private SlowOutputStream(Duration duration) {
            this.duration = duration;
        }

        @Override
        public void close() {
            closed = true;
        }

        @Override
        public void flush() {
            flushed = true;
        }

        @Override
        public synchronized void write(byte[] bytes, int offset, int length) {
            super.write(bytes, offset, length);

            lengths.add(length);

            clock.advance(duration);
        }
    }
}
