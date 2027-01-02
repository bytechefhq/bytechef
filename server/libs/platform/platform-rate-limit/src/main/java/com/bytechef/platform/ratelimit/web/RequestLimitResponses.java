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

package com.bytechef.platform.ratelimit.web;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.ratelimit.RateLimitDecision;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/**
 * @author Ivica Cardic
 */
public final class RequestLimitResponses {

    private RequestLimitResponses() {
    }

    public static ResponseEntity<Map<String, Object>> toResponseEntity(RateLimitDecision rateLimitDecision) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
            .header(HttpHeaders.RETRY_AFTER, String.valueOf(rateLimitDecision.getRetryAfterSeconds()))
            .contentType(MediaType.APPLICATION_PROBLEM_JSON)
            .body(getBody(rateLimitDecision));
    }

    public static void write(RateLimitDecision rateLimitDecision, HttpServletResponse httpServletResponse)
        throws IOException {

        httpServletResponse.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        httpServletResponse.setHeader(
            HttpHeaders.RETRY_AFTER, String.valueOf(rateLimitDecision.getRetryAfterSeconds()));
        httpServletResponse.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);

        String json = JsonUtils.write(getBody(rateLimitDecision));

        OutputStream outputStream = httpServletResponse.getOutputStream();

        outputStream.write(json.getBytes(StandardCharsets.UTF_8));
    }

    private static Map<String, Object> getBody(RateLimitDecision rateLimitDecision) {
        return Map.of(
            "detail", rateLimitDecision.getRefusalMessage(), "status", HttpStatus.TOO_MANY_REQUESTS.value(), "title",
            HttpStatus.TOO_MANY_REQUESTS.getReasonPhrase());
    }
}
