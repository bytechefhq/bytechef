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

import com.bytechef.platform.data.table.configuration.domain.DataTableFileContent;
import com.bytechef.platform.data.table.domain.DataTableFileReader;
import com.bytechef.platform.data.table.file.limit.DataTableFileReadLimiter;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;

/**
 * @author Ivica Cardic
 */
public final class DataTableFileResponses {

    private DataTableFileResponses() {
    }

    public static void send(
        DataTableFileReader dataTableFileReader, DataTableFileReadLimiter dataTableFileReadLimiter,
        DataTableFileContentWriter dataTableFileContentWriter, Supplier<DataTableFileContent> supplier,
        HttpServletResponse httpServletResponse) throws IOException {

        IOException sendingException = dataTableFileReadLimiter.read(
            dataTableFileReader,
            () -> fetchSendingException(dataTableFileContentWriter, supplier.get(), httpServletResponse));

        if (sendingException != null) {
            throw sendingException;
        }
    }

    private static @Nullable IOException fetchSendingException(
        DataTableFileContentWriter dataTableFileContentWriter, DataTableFileContent dataTableFileContent,
        HttpServletResponse httpServletResponse) {

        HttpHeaders httpHeaders = DataTableFileHttpHeaders.of(dataTableFileContent);

        httpHeaders.forEach(
            (name, values) -> values.forEach(value -> httpServletResponse.addHeader(name, value)));

        try {
            dataTableFileContentWriter.write(dataTableFileContent.content(), httpServletResponse.getOutputStream());

            return null;
        } catch (IOException ioException) {
            return ioException;
        }
    }
}
