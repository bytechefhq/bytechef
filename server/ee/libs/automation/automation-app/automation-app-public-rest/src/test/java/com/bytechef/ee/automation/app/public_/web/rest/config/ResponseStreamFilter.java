/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.public_.web.rest.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;
import java.io.IOException;
import java.io.OutputStream;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ResponseStreamFilter extends OncePerRequestFilter {

    public static final String OUTPUT_STREAM_ATTRIBUTE = "testOutputStream";

    @Override
    protected void doFilterInternal(
        HttpServletRequest httpServletRequest, HttpServletResponse httpServletResponse, FilterChain filterChain)
        throws ServletException, IOException {

        Object outputStream = httpServletRequest.getAttribute(OUTPUT_STREAM_ATTRIBUTE);

        if (outputStream == null) {
            filterChain.doFilter(httpServletRequest, httpServletResponse);

            return;
        }

        filterChain.doFilter(
            httpServletRequest, new StreamResponseWrapper(httpServletResponse, (OutputStream) outputStream));
    }

    private static final class StreamResponseWrapper extends HttpServletResponseWrapper {

        private final OutputStream outputStream;

        private StreamResponseWrapper(HttpServletResponse httpServletResponse, OutputStream outputStream) {
            super(httpServletResponse);

            this.outputStream = outputStream;
        }

        @Override
        public ServletOutputStream getOutputStream() {
            return new DelegatingServletOutputStream(outputStream);
        }
    }

    private static final class DelegatingServletOutputStream extends ServletOutputStream {

        private final OutputStream outputStream;

        private DelegatingServletOutputStream(OutputStream outputStream) {
            this.outputStream = outputStream;
        }

        @Override
        public boolean isReady() {
            return true;
        }

        @Override
        public void setWriteListener(WriteListener writeListener) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void write(byte[] bytes, int offset, int length) throws IOException {
            outputStream.write(bytes, offset, length);
        }

        @Override
        public void write(int value) throws IOException {
            outputStream.write(value);
        }
    }
}
