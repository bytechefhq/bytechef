/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.rest;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.dto.AppChatDTO;
import com.bytechef.ee.automation.app.dto.AppConversationDTO;
import com.bytechef.ee.automation.app.dto.AppConversationMessageDTO;
import com.bytechef.ee.automation.app.facade.AppConversationFacade;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.ByteChefAppCallAuthorizer;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.InputStream;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@RestController("com.bytechef.ee.automation.app.web.rest.ByteChefAppConversationApiController")
@RequestMapping("${openapi.openAPIDefinition.base-path.automation:}/internal/bytechef-app-instances")
@ConditionalOnCoordinator
@ConditionalOnEEVersion
public class ByteChefAppConversationApiController extends AbstractByteChefAppApiController {

    private final AppConversationFacade appConversationFacade;
    private final ByteChefAppCallAuthorizer byteChefAppCallAuthorizer;
    private final ByteChefAppCallRequestReader byteChefAppCallRequestReader;

    @SuppressFBWarnings("EI")
    public ByteChefAppConversationApiController(
        AppConversationFacade appConversationFacade, ApplicationProperties applicationProperties,
        ByteChefAppCallAuthorizer byteChefAppCallAuthorizer, ObjectMapper objectMapper) {

        this.appConversationFacade = appConversationFacade;
        this.byteChefAppCallAuthorizer = byteChefAppCallAuthorizer;
        this.byteChefAppCallRequestReader = new ByteChefAppCallRequestReader(applicationProperties, objectMapper);
    }

    @GetMapping("/{id}/agents/{agentKey}/chat")
    public ResponseEntity<AppChatDTO> getChat(@PathVariable long id, @PathVariable String agentKey) {
        AppPrincipal appPrincipal = byteChefAppCallAuthorizer.authorizeWithoutCounting(id);

        return toJsonResponse(HttpStatus.OK, runAs(appPrincipal, () -> appConversationFacade.getChat(agentKey)));
    }

    @GetMapping("/{id}/conversations/{conversationId}")
    public ResponseEntity<AppConversationDTO> getConversation(
        @PathVariable long id, @PathVariable String conversationId) {

        AppPrincipal appPrincipal = byteChefAppCallAuthorizer.authorizeWithoutCounting(id);

        return toJsonResponse(
            HttpStatus.OK, runAs(appPrincipal, () -> appConversationFacade.getConversation(conversationId)));
    }

    @PostMapping(
        path = "/{id}/agents/{agentKey}/conversations/{conversationId}/messages",
        consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<AppConversationMessageDTO> sendMessage(
        @PathVariable long id, @PathVariable String agentKey, @PathVariable String conversationId,
        InputStream inputStream) {

        AppPrincipal appPrincipal = byteChefAppCallAuthorizer.authorizeWithoutCounting(id);

        ByteChefAppMessageRequest byteChefAppMessageRequest = byteChefAppCallRequestReader.readMessageRequest(
            inputStream);

        return toJsonResponse(
            HttpStatus.ACCEPTED,
            runAs(
                appPrincipal,
                () -> appConversationFacade.sendMessage(
                    agentKey, conversationId, byteChefAppMessageRequest.clientMessageId(),
                    byteChefAppMessageRequest.text())));
    }

    @PostMapping("/{id}/conversations/{conversationId}/stop")
    public ResponseEntity<Void> stopAnswer(@PathVariable long id, @PathVariable String conversationId) {
        AppPrincipal appPrincipal = byteChefAppCallAuthorizer.authorizeWithoutCounting(id);

        runAs(appPrincipal, () -> {
            appConversationFacade.stopAnswer(conversationId);

            return true;
        });

        return ResponseEntity.noContent()
            .cacheControl(CacheControl.noStore())
            .build();
    }

    private static <T> ResponseEntity<T> toJsonResponse(HttpStatus httpStatus, T body) {
        return ResponseEntity.status(httpStatus)
            .cacheControl(CacheControl.noStore())
            .contentType(MediaType.APPLICATION_JSON)
            .body(body);
    }
}
