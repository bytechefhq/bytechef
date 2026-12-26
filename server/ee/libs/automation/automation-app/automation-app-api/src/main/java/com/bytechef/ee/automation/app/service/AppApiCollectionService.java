/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import com.bytechef.ee.automation.app.domain.AppApiCollection;
import com.bytechef.ee.automation.app.needs.AppNeeds.ApiCollectionNeed;
import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppApiCollectionService {

    AppApiCollection confirm(long appInstanceId, String key, ApiCollectionNeed need, long apiCollectionId);

    void deleteBindings(long appInstanceId);

    List<AppApiCollection> getBindings(long appInstanceId);

    List<AppApiCollection> getConfirmedRows(long appInstanceId);

    boolean withdraw(long appInstanceId, String key, String needHash);
}
