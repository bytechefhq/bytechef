/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.facade;

import com.bytechef.ee.embedded.workflow.execution.dto.AppEventDispatchRequestDTO;
import com.bytechef.ee.embedded.workflow.execution.dto.AppEventDispatchResultDTO;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppEventDispatchFacade {

    /**
     * Creates and starts one run for each subscribed trigger. Repeating a request with the same key starts only the
     * runs that are missing or that were created but never started. Must not be called inside a transaction.
     */
    AppEventDispatchResultDTO dispatch(AppEventDispatchRequestDTO appEventDispatchRequestDTO);
}
