/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.webhook.web.rest;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.platform.webhook.web.rest.handler.MicrosoftTeamsBotInteractivityHandler;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @author Ivica Cardic
 */
@RestController
@ConditionalOnCoordinator
public class MicrosoftTeamsBotInteractivityController {

    private final MicrosoftTeamsBotInteractivityHandler microsoftTeamsBotInteractivityHandler;

    @SuppressFBWarnings("EI")
    public MicrosoftTeamsBotInteractivityController(
        MicrosoftTeamsBotInteractivityHandler microsoftTeamsBotInteractivityHandler) {

        this.microsoftTeamsBotInteractivityHandler = microsoftTeamsBotInteractivityHandler;
    }

    @SuppressFBWarnings(
        value = "SPRING_CSRF_UNRESTRICTED_REQUEST_MAPPING",
        justification = "CSRF does not apply: Microsoft Teams posts here directly, authenticated by a signed token")
    @PostMapping(value = "/microsoft-teams/interactivity", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> handleInteractivity(HttpServletRequest httpServletRequest)
        throws IOException {

        InputStream inputStream = httpServletRequest.getInputStream();

        byte[] bodyBytes = inputStream.readNBytes(MicrosoftTeamsBotInteractivityHandler.MAX_BODY_LENGTH + 1);

        if (bodyBytes.length > MicrosoftTeamsBotInteractivityHandler.MAX_BODY_LENGTH) {
            return ResponseEntity.status(HttpStatus.CONTENT_TOO_LARGE)
                .build();
        }

        List<String> authorizationHeaders = Collections.list(
            httpServletRequest.getHeaders(HttpHeaders.AUTHORIZATION));

        MicrosoftTeamsBotInteractivityHandler.Result result = microsoftTeamsBotInteractivityHandler.handle(
            new String(bodyBytes, StandardCharsets.UTF_8),
            authorizationHeaders.size() == 1 ? authorizationHeaders.getFirst() : null);

        if (!result.handled()) {
            return ResponseEntity.ok()
                .build();
        }

        return ResponseEntity.status(result.status())
            .body(result.body());
    }
}
