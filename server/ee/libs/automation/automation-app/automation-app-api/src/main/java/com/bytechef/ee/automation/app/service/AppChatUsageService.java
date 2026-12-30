/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import java.time.LocalDate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppChatUsageService {

    int deleteUsages(LocalDate before);

    long getTotal(long appInstanceId, LocalDate usageDate);

    int increment(long userId, long appInstanceId, LocalDate usageDate);
}
