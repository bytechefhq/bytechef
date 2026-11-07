/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.remote.web.rest.service;

import com.bytechef.ee.platform.component.rule.domain.ComponentRule;
import com.bytechef.ee.platform.component.rule.service.ComponentRuleService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.swagger.v3.oas.annotations.Hidden;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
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
@RequestMapping("/remote/component-rule-service")
@ConditionalOnEEVersion
public class RemoteComponentRuleServiceController {

    private final ComponentRuleService componentRuleService;

    @SuppressFBWarnings("EI")
    public RemoteComponentRuleServiceController(ComponentRuleService componentRuleService) {
        this.componentRuleService = componentRuleService;
    }

    @RequestMapping(
        method = RequestMethod.GET,
        value = "/get-enabled-component-rules/{componentName}",
        produces = {
            "application/json"
        })
    public ResponseEntity<List<ComponentRule>> getEnabledComponentRules(
        @PathVariable String componentName, @RequestParam(required = false) @Nullable Long workspaceId) {

        return ResponseEntity.ok(componentRuleService.getEnabledComponentRules(componentName, workspaceId));
    }
}
