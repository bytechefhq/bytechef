/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.dto.ByteChefAppTablePageDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppTableQueryDTO;
import java.util.Map;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ByteChefAppTableExecutionFacade {

    void delete(String key, long rowId);

    Map<String, Object> insert(String key, Map<String, Object> values);

    ByteChefAppTablePageDTO list(String key, ByteChefAppTableQueryDTO query);

    Map<String, Object> update(String key, long rowId, Map<String, Object> values);
}
