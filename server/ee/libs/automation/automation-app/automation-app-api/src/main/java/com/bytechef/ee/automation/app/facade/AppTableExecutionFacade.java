/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.dto.AppTableOptionsDTO;
import com.bytechef.ee.automation.app.dto.AppTablePageDTO;
import com.bytechef.ee.automation.app.dto.AppTableQueryDTO;
import com.bytechef.ee.automation.app.dto.AppTableSummaryDTO;
import com.bytechef.ee.automation.app.dto.AppTableSummaryQueryDTO;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppTableExecutionFacade {

    void delete(String key, long rowId);

    Map<String, Object> insert(String key, Map<String, Object> values);

    AppTablePageDTO list(String key, AppTableQueryDTO query);

    AppTableOptionsDTO options(String key, String column, @Nullable String search, int limit, int offset);

    AppTableSummaryDTO summarize(String key, AppTableSummaryQueryDTO query);

    Map<String, Object> update(String key, long rowId, Map<String, Object> values);
}
