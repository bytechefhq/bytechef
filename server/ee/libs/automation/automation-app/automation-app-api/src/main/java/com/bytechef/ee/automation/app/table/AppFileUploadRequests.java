/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.table;

import com.bytechef.exception.ConfigurationException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import org.jspecify.annotations.Nullable;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.web.HttpMediaTypeNotSupportedException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class AppFileUploadRequests {

    private AppFileUploadRequests() {
    }

    public static OptionalLong getAnnouncedLength(HttpServletRequest httpServletRequest) {
        long contentLength = httpServletRequest.getContentLengthLong();

        return contentLength < 0 ? OptionalLong.empty() : OptionalLong.of(contentLength);
    }

    public static Map<String, String> readParameters(HttpServletRequest httpServletRequest, String... names)
        throws HttpMediaTypeNotSupportedException {

        checkContentType(httpServletRequest);

        Map<String, String> parameters = new HashMap<>();

        for (String name : names) {
            parameters.put(name, readParameter(httpServletRequest, name));
        }

        return parameters;
    }

    private static void checkContentType(HttpServletRequest httpServletRequest)
        throws HttpMediaTypeNotSupportedException {

        MediaType contentType = fetchContentType(httpServletRequest);

        if (contentType == null || !contentType.equalsTypeAndSubtype(MediaType.APPLICATION_OCTET_STREAM)) {
            throw new HttpMediaTypeNotSupportedException(contentType, List.of(MediaType.APPLICATION_OCTET_STREAM));
        }
    }

    private static @Nullable MediaType fetchContentType(HttpServletRequest httpServletRequest) {
        String contentType = httpServletRequest.getContentType();

        if (contentType == null || contentType.isBlank()) {
            return null;
        }

        try {
            return MediaType.parseMediaType(contentType);
        } catch (InvalidMediaTypeException invalidMediaTypeException) {
            return null;
        }
    }

    private static ConfigurationException newInvalidParameterException(String name) {
        return AppTableCallReader.invalid("'%s' must be given once, as text".formatted(name));
    }

    private static String readParameter(HttpServletRequest httpServletRequest, String name) {
        String[] values;

        try {
            values = httpServletRequest.getParameterValues(name);
        } catch (IllegalStateException illegalStateException) {
            throw newInvalidParameterException(name);
        }

        if (values == null || values.length != 1 || values[0].isBlank() || values[0].indexOf('\0') >= 0) {
            throw newInvalidParameterException(name);
        }

        return values[0];
    }
}
