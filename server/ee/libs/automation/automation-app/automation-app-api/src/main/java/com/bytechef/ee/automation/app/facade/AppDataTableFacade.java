/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.dto.AppDataTableBindingDTO;
import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppDataTableFacade {

    AppDataTableBindingDTO bind(long appInstanceId, AppDataTableBindingDTO binding);

    List<AppDataTableBindingDTO> getBindings(long appInstanceId);

    void unbind(long appInstanceId, String key);
}
