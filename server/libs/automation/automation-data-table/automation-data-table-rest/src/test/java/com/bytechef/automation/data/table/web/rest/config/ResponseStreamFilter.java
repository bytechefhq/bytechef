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

package com.bytechef.automation.data.table.web.rest.config;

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
