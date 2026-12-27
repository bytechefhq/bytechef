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

import com.bytechef.platform.data.table.exception.DataTableFileNotSentException;
import java.io.IOException;
import java.io.OutputStream;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * @author Ivica Cardic
 */
public final class DataTableFileContentWriter {

    private static final Duration MAX_DURATION = Duration.ofMinutes(2);
    private static final int PIECE_SIZE = 8192;

    private final Clock clock;

    public DataTableFileContentWriter(Clock clock) {
        this.clock = clock;
    }

    public void write(byte[] content, OutputStream outputStream) throws IOException {
        Instant start = clock.instant();
        int offset = 0;

        while (offset < content.length) {
            Duration duration = Duration.between(start, clock.instant());

            if (duration.compareTo(MAX_DURATION) > 0) {
                outputStream.close();

                throw new DataTableFileNotSentException();
            }

            int length = Math.min(PIECE_SIZE, content.length - offset);

            outputStream.write(content, offset, length);

            offset += length;
        }

        outputStream.flush();
    }
}
