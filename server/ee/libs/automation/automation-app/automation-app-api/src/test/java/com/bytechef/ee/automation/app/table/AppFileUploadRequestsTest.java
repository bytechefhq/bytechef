/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.table;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.exception.ConfigurationException;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.HttpMediaTypeNotSupportedException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppFileUploadRequestsTest {

    private final MockHttpServletRequest httpServletRequest = new MockHttpServletRequest("POST", "/uploads");

    @ParameterizedTest
    @ValueSource(strings = {
        "application/octet-stream", "Application/Octet-Stream; charset=UTF-8"
    })
    void testTakesBytes(String contentType) {
        httpServletRequest.setContentType(contentType);

        assertThatCode(() -> AppFileUploadRequests.checkContentType(httpServletRequest)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
        " ", "application/json", "application/x-www-form-urlencoded", "multipart/form-data; boundary=x", "image/png",
        "application/*", "*/*", "nothing"
    })
    void testRefusesEveryOtherContentType(@Nullable String contentType) {
        httpServletRequest.setContentType(contentType);

        assertThatExceptionOfType(HttpMediaTypeNotSupportedException.class)
            .isThrownBy(() -> AppFileUploadRequests.checkContentType(httpServletRequest));
    }

    @Test
    void testAnnouncedLength() {
        assertThat(AppFileUploadRequests.getAnnouncedLength(httpServletRequest)).isEmpty();

        httpServletRequest.setContent(new byte[0]);

        assertThat(AppFileUploadRequests.getAnnouncedLength(httpServletRequest)).hasValue(0);

        httpServletRequest.setContent(new byte[3]);

        assertThat(AppFileUploadRequests.getAnnouncedLength(httpServletRequest)).hasValue(3);
    }

    @Test
    void testReadsAParameter() {
        httpServletRequest.setParameter("column", "photo");

        assertThat(AppFileUploadRequests.readParameter(httpServletRequest, "column")).isEqualTo("photo");
    }

    @Test
    void testRefusesAMissingRepeatedOrEmptyParameter() {
        assertParameterRefused();

        httpServletRequest.setParameter("column", "photo", "title");

        assertParameterRefused();

        for (String value : new String[] {
            "", " ", "a\0"
        }) {
            httpServletRequest.setParameter("column", value);

            assertParameterRefused();
        }
    }

    @Test
    void testRefusesParametersThatCannotBeRead() {
        MockHttpServletRequest brokenHttpServletRequest = new MockHttpServletRequest() {

            @Override
            public String[] getParameterValues(String name) {
                throw new IllegalStateException("leakedMarker");
            }
        };

        assertParameterRefused(brokenHttpServletRequest);
    }

    private void assertParameterRefused() {
        assertParameterRefused(httpServletRequest);
    }

    private static void assertParameterRefused(MockHttpServletRequest httpServletRequest) {
        assertThatExceptionOfType(ConfigurationException.class)
            .isThrownBy(() -> AppFileUploadRequests.readParameter(httpServletRequest, "column"))
            .withMessage("'column' must be given once, as text")
            .satisfies(
                exception -> assertThat(exception.getErrorKey()).isEqualTo(
                    AppErrorType.APP_CALL_INVALID.getErrorKey()));
    }
}
