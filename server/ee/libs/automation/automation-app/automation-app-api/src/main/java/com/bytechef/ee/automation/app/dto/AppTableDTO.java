/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.dto;

import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.platform.data.table.domain.ColumnType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
public record AppTableDTO(
    String key, AppTableRows rows, boolean available, Map<String, ColumnType> columns, List<String> writableColumns,
    List<AppDataTableOperation> operations, Map<String, Link> links, boolean needsUser) {

    @SuppressFBWarnings("EI")
    public record Link(Map<String, ColumnType> columns, String labelColumn) {
    }
}
