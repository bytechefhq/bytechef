/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.dto.AppFileUploadDTO;
import com.bytechef.ee.automation.app.dto.AppTableDTO;
import com.bytechef.ee.automation.app.dto.AppTableOptionsDTO;
import com.bytechef.ee.automation.app.dto.AppTablePageDTO;
import com.bytechef.ee.automation.app.dto.AppTableQueryDTO;
import com.bytechef.ee.automation.app.dto.AppTableRows;
import com.bytechef.ee.automation.app.dto.AppTableSummaryDTO;
import com.bytechef.ee.automation.app.dto.AppTableSummaryQueryDTO;
import com.bytechef.ee.automation.app.table.AppFilePurpose;
import com.bytechef.platform.data.table.configuration.domain.DataTableFileContent;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppTableExecutionFacade {

    void delete(String key, @Nullable AppTableRows rows, long rowId);

    DataTableFileContent getFile(
        String key, @Nullable AppTableRows rows, long rowId, @Nullable String column,
        @Nullable AppFilePurpose purpose);

    List<AppTableDTO> getTables();

    Map<String, Object> insert(String key, @Nullable AppTableRows rows, Map<String, Object> values);

    AppTablePageDTO list(String key, @Nullable AppTableRows rows, AppTableQueryDTO query);

    AppTableOptionsDTO options(
        String key, @Nullable AppTableRows rows, String column, @Nullable String search, int limit, int offset);

    AppTableSummaryDTO summarize(String key, @Nullable AppTableRows rows, AppTableSummaryQueryDTO query);

    Map<String, Object> update(String key, @Nullable AppTableRows rows, long rowId, Map<String, Object> values);

    AppFileUploadDTO uploadFile(
        String key, @Nullable AppTableRows rows, @Nullable String column, @Nullable String name,
        OptionalLong announcedLength, InputStream inputStream);
}
