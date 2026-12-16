/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.listener;

import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.data.relational.core.mapping.event.AbstractRelationalEventListener;
import org.springframework.data.relational.core.mapping.event.BeforeDeleteEvent;
import org.springframework.data.relational.core.mapping.event.Identifier;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class ByteChefAppWorkspaceDeletedListener extends AbstractRelationalEventListener<Workspace> {

    private final AppService appService;

    @SuppressFBWarnings("EI")
    public ByteChefAppWorkspaceDeletedListener(AppService appService) {
        this.appService = appService;
    }

    @Override
    protected void onBeforeDelete(BeforeDeleteEvent<Workspace> event) {
        Identifier identifier = event.getId();

        appService.clearSourceAssetFiles((Long) identifier.getValue());
    }
}
