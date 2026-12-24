/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.rest;

import com.bytechef.ee.automation.app.dto.AppTableQueryDTO;
import com.bytechef.ee.automation.app.dto.AppTableSummaryQueryDTO;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
sealed interface ByteChefAppCallRequest {

    record DeleteRow(String key, long rowId) implements ByteChefAppCallRequest {
    }

    record GetRun(String runId) implements ByteChefAppCallRequest {
    }

    @SuppressFBWarnings("EI")
    record InsertRow(String key, Map<String, Object> values) implements ByteChefAppCallRequest {
    }

    record ListOptions(String key, String column, @Nullable String search, int limit, int offset)
        implements ByteChefAppCallRequest {
    }

    record ListRows(String key, AppTableQueryDTO query) implements ByteChefAppCallRequest {
    }

    @SuppressFBWarnings("EI")
    record RunWorkflow(String key, Map<String, Object> input) implements ByteChefAppCallRequest {
    }

    record SummarizeRows(String key, AppTableSummaryQueryDTO query) implements ByteChefAppCallRequest {
    }

    @SuppressFBWarnings("EI")
    record UpdateRow(String key, long rowId, Map<String, Object> values) implements ByteChefAppCallRequest {
    }
}
