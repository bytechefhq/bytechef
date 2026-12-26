/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import com.bytechef.ee.automation.app.domain.AppDataTable;
import com.bytechef.ee.automation.app.dto.AppDataTableBindingDTO;
import java.util.List;
import java.util.Optional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppDataTableService {

    AppDataTable bind(long appInstanceId, AppDataTableBindingDTO binding);

    void deleteBindings(long appInstanceId);

    Optional<AppDataTable> fetchBinding(long appInstanceId, String key);

    List<AppDataTable> getBindings(long appInstanceId);

    boolean unbind(long appInstanceId, String key);
}
