/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import com.bytechef.ee.automation.app.repository.AppChatUsageRepository;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class AppChatUsageServiceImpl implements AppChatUsageService {

    private final AppChatUsageRepository appChatUsageRepository;

    @SuppressFBWarnings("EI")
    public AppChatUsageServiceImpl(AppChatUsageRepository appChatUsageRepository) {
        this.appChatUsageRepository = appChatUsageRepository;
    }

    @Override
    public int deleteUsages(LocalDate before) {
        return appChatUsageRepository.deleteAllByUsageDateBefore(before);
    }

    @Override
    @Transactional(readOnly = true)
    public long getTotal(long appInstanceId, LocalDate usageDate) {
        return appChatUsageRepository.sumByAppInstanceIdAndUsageDate(appInstanceId, usageDate);
    }

    @Override
    public int increment(long userId, long appInstanceId, LocalDate usageDate) {
        return appChatUsageRepository.increment(userId, appInstanceId, usageDate);
    }
}
