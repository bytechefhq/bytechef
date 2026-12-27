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
import com.bytechef.platform.data.table.file.util.DataTableFileResponses;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.function.Supplier;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class AppFileReads {

    private AppFileReads() {
    }

    public static void send(
        AppPrincipal appPrincipal, DataTableFileReadLimiter dataTableFileReadLimiter,
        DataTableFileContentWriter dataTableFileContentWriter, Supplier<DataTableFileContent> supplier,
        HttpServletResponse httpServletResponse) throws IOException {

        AppUser appUser = appPrincipal.user();

        DataTableFileReader dataTableFileReader = new DataTableFileReader(
            appPrincipal.tenantId(), appUser == null ? null : appUser.login(), appPrincipal.appInstanceId());

        try {
            DataTableFileResponses.send(
                dataTableFileReader, dataTableFileReadLimiter, dataTableFileContentWriter, supplier,
                httpServletResponse);
        } catch (DataTableFileReadLimitExceededException dataTableFileReadLimitExceededException) {
            throw new AppCallLimitExceededException(
                dataTableFileReadLimitExceededException.getMessage(),
                dataTableFileReadLimitExceededException.getRetryAfterSeconds());
        }
    }
}
