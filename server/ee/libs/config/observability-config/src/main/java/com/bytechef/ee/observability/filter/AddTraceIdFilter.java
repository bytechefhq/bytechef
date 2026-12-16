/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.observability.filter;

import io.micrometer.tracing.CurrentTraceContext;
import io.micrometer.tracing.TraceContext;
import io.micrometer.tracing.Tracer;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.jspecify.annotations.Nullable;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * @version ee
 *
 * @author Matija Petanjek
 */
class AddTraceIdFilter extends OncePerRequestFilter {

    private final Tracer tracer;

    AddTraceIdFilter(Tracer tracer) {
        this.tracer = tracer;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
        throws ServletException, IOException {
        String traceId = getTraceId();

        if (traceId != null) {
            response.setHeader("X-Trace-Id", traceId);
        }

        filterChain.doFilter(request, response);
    }

    private @Nullable String getTraceId() {
        CurrentTraceContext currentTraceContext = this.tracer.currentTraceContext();

        TraceContext context = currentTraceContext.context();

        return context != null ? context.traceId() : null;
    }
}
