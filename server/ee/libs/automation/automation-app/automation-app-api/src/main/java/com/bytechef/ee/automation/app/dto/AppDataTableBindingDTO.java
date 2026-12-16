/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.dto;

import com.bytechef.ee.automation.app.domain.AppDataTable;
import com.bytechef.ee.automation.app.domain.AppDataTableOperation;
import com.bytechef.ee.automation.app.domain.AppServerSetValue;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
public record AppDataTableBindingDTO(
    String key, long dataTableId, Set<AppDataTableOperation> operations, @Nullable String ownerColumn,
    List<String> writableColumns, Map<String, AppServerSetValue> serverSetValues) {

    public static AppDataTableBindingDTO of(AppDataTable appDataTable) {
        return new AppDataTableBindingDTO(
            appDataTable.getKey(), appDataTable.getDataTableId(), appDataTable.getOperations(),
            appDataTable.getOwnerColumn(), appDataTable.getWritableColumns(), appDataTable.getServerSetValues());
    }
}
