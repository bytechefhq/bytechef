/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import com.bytechef.ee.automation.app.domain.AppDataTable;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppDataTableService {

    AppDataTable confirm(
        long appInstanceId, String key, TableNeed need, long dataTableId, Map<String, Long> linkedDataTableIds);

    void deleteBindings(long appInstanceId);

    Optional<AppDataTable> fetchBinding(long appInstanceId, String key);

    List<AppDataTable> getBindings(long appInstanceId);

    List<AppDataTable> getConfirmedRows(long appInstanceId);

    List<AppDataTable> getConfirmedRows(Collection<Long> appInstanceIds);

    boolean withdraw(long appInstanceId, String key, String needHash);
}
