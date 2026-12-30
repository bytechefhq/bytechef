/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.service;

import com.bytechef.ee.embedded.configuration.domain.AppEvent;
import java.util.List;
import java.util.Optional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppEventService {

    /**
     * Creates an event. The name must be unused and addressable, that is start with a letter or a digit and contain
     * only letters, digits, '.', '_' and '-'.
     */
    AppEvent create(AppEvent appEvent);

    boolean delete(long id);

    /**
     * Returns the event with exactly this name. Upper and lower case count.
     */
    Optional<AppEvent> fetchAppEvent(String name);

    AppEvent getAppEvent(long id);

    List<AppEvent> getAppEvents();

    /**
     * Updates an event. A new name must follow the same rules as in {@link #create}; an unchanged older name that does
     * not follow them is kept.
     */
    AppEvent update(AppEvent appEvent);
}
