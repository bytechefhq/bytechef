/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.table;

import com.bytechef.ee.automation.app.exception.AppCallLimitExceededException;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.AppUser;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileContent;
import com.bytechef.platform.data.table.domain.DataTableFileReader;
import com.bytechef.platform.data.table.exception.DataTableFileReadLimitExceededException;
import com.bytechef.platform.data.table.file.limit.DataTableFileReadLimiter;
import com.bytechef.platform.data.table.file.util.DataTableFileContentWriter;
import com.bytechef.platform.data.table.file.util.DataTableFileHttpHeaders;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class AppFileReads {

    private AppFileReads() {
    }

    public static <T> T read(DataTableFileReadLimiter dataTableFileReadLimiter, Supplier<T> supplier) {
        AppPrincipal appPrincipal = AppPrincipal.getCurrent();

        AppUser appUser = appPrincipal.user();

        DataTableFileReader dataTableFileReader = new DataTableFileReader(
            appPrincipal.tenantId(), appUser == null ? null : appUser.login(), appPrincipal.appInstanceId());

        try {
            return dataTableFileReadLimiter.read(dataTableFileReader, supplier);
        } catch (DataTableFileReadLimitExceededException dataTableFileReadLimitExceededException) {
            throw new AppCallLimitExceededException(
                dataTableFileReadLimitExceededException.getMessage(),
                dataTableFileReadLimitExceededException.getRetryAfterSeconds());
        }
    }

    public static void send(
        DataTableFileReadLimiter dataTableFileReadLimiter, DataTableFileContentWriter dataTableFileContentWriter,
        Supplier<DataTableFileContent> supplier, HttpServletResponse httpServletResponse) throws IOException {

        IOException sendingException = read(
            dataTableFileReadLimiter,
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
