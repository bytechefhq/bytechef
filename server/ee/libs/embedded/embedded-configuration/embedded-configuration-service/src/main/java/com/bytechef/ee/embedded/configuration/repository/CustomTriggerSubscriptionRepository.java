/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.repository;

import com.bytechef.ee.embedded.configuration.domain.TriggerSubscription;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface CustomTriggerSubscriptionRepository {

    Page<TriggerSubscription> findAll(
        int environment, @Nullable Long connectedUserId, @Nullable String componentName, @Nullable Integer status,
        Pageable pageable);
}
