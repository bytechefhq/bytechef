/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.dto.AppDataTableBindingDTO;
import com.bytechef.ee.automation.app.service.AppDataTableService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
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
public class AppDataTableFacadeImpl implements AppDataTableFacade {

    private final AppDataTableService appDataTableService;

    @SuppressFBWarnings("EI")
    public AppDataTableFacadeImpl(AppDataTableService appDataTableService) {
        this.appDataTableService = appDataTableService;
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppInstanceAccess(#appInstanceId) and hasPermission(#appInstanceId, " +
        "'AppInstance', 'APP_MANAGE')")
    @Transactional(readOnly = true)
    public List<AppDataTableBindingDTO> getBindings(long appInstanceId) {
        return appDataTableService.getBindings(appInstanceId)
            .stream()
            .map(AppDataTableBindingDTO::of)
            .toList();
    }
}
