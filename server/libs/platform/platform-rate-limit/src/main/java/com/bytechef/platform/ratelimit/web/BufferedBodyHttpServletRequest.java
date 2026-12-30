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

import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.util.StreamUtils;

/**
 * @author Ivica Cardic
 */
final class BufferedBodyHttpServletRequest extends HttpServletRequestWrapper {

    private final byte[] content;

    BufferedBodyHttpServletRequest(HttpServletRequest httpServletRequest) throws IOException {
        super(httpServletRequest);

        this.content = StreamUtils.copyToByteArray(httpServletRequest.getInputStream());
    }

    String getBody() {
        return new String(content, getCharset());
    }

    @Override
    public ServletInputStream getInputStream() {
        return new BufferedServletInputStream(new ByteArrayInputStream(content));
    }

    @Override
    public BufferedReader getReader() {
        return new BufferedReader(new InputStreamReader(getInputStream(), getCharset()));
    }

    private Charset getCharset() {
        String contentType = getContentType();

        if (contentType == null) {
            return StandardCharsets.UTF_8;
        }

        try {
            MediaType mediaType = MediaType.parseMediaType(contentType);

            Charset charset = mediaType.getCharset();

            return charset == null ? StandardCharsets.UTF_8 : charset;
        } catch (InvalidMediaTypeException invalidMediaTypeException) {
            return StandardCharsets.UTF_8;
        }
    }

    private static final class BufferedServletInputStream extends ServletInputStream {

        private final ByteArrayInputStream byteArrayInputStream;

        private BufferedServletInputStream(ByteArrayInputStream byteArrayInputStream) {
            this.byteArrayInputStream = byteArrayInputStream;
        }

        @Override
        public boolean isFinished() {
            return byteArrayInputStream.available() == 0;
        }

        @Override
        public boolean isReady() {
            return true;
        }

        @Override
        public int read() {
            return byteArrayInputStream.read();
        }

        @Override
        public int read(byte[] bytes, int offset, int length) {
            return byteArrayInputStream.read(bytes, offset, length);
        }

        @Override
        public void setReadListener(ReadListener readListener) {
            throw new UnsupportedOperationException();
        }
    }
}
