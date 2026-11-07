/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.remote.web.rest.service;

import com.bytechef.ee.platform.component.rule.domain.ComponentRuleSettings;
import com.bytechef.ee.platform.component.rule.service.ComponentRuleSettingsService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.swagger.v3.oas.annotations.Hidden;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Hidden
@RestController
@RequestMapping("/remote/component-rule-settings-service")
@ConditionalOnEEVersion
public class RemoteComponentRuleSettingsServiceController {

    private final ComponentRuleSettingsService componentRuleSettingsService;

    @SuppressFBWarnings("EI")
    public RemoteComponentRuleSettingsServiceController(ComponentRuleSettingsService componentRuleSettingsService) {
        this.componentRuleSettingsService = componentRuleSettingsService;
    }

    @RequestMapping(
        method = RequestMethod.GET,
        value = "/get-settings",
        produces = {
            "application/json"
        })
    public ResponseEntity<ComponentRuleSettings> getSettings(
        @RequestParam(required = false) @Nullable Long workspaceId) {

        return ResponseEntity.ok(componentRuleSettingsService.getSettings(workspaceId));
    }
}
