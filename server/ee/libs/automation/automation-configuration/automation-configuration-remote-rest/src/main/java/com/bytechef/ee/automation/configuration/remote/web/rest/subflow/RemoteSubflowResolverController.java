/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.remote.web.rest.subflow;

import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver.Subflow;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Hidden
@RestController
@RequestMapping("/remote/subflow-resolver")
public class RemoteSubflowResolverController {

    private final SubflowResolver subflowResolver;

    @SuppressFBWarnings("EI")
    public RemoteSubflowResolverController(SubflowResolver subflowResolver) {
        this.subflowResolver = subflowResolver;
    }

    @RequestMapping(
        method = RequestMethod.POST,
        value = "/resolve-subflow")
    public ResponseEntity<Subflow> resolveSubflow(@Valid @RequestBody ResolveSubflowRequest resolveSubflowRequest) {
        return ResponseEntity.ok(
            subflowResolver.resolveSubflow(
                resolveSubflowRequest.workflowUuid, resolveSubflowRequest.triggerName,
                resolveSubflowRequest.editorEnvironment));
    }

    public record ResolveSubflowRequest(String workflowUuid, String triggerName, boolean editorEnvironment) {
    }
}
