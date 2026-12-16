/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.observability.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * @version ee
 *
 * @author Matija Petanjek
 */
class HeaderLoggerFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(HeaderLoggerFilter.class);

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
        throws ServletException, IOException {

        logHeaders(request);

        filterChain.doFilter(request, response);
    }

    private void logHeaders(HttpServletRequest request) {
        request.getHeaderNames()
            .asIterator()
            .forEachRemaining(header -> {
                List<String> values = new ArrayList<>();

                request.getHeaders(header)
                    .asIterator()
                    .forEachRemaining(values::add);

                log.debug("{}: {}", header, values.size() == 1 ? values.getFirst() : values);
            });
    }
}
