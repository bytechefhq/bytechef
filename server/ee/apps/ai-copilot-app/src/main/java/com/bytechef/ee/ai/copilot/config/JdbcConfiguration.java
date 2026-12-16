/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.copilot.config;

import com.bytechef.ai.copilot.repository.converter.ListDoubleToPGObjectConverter;
import com.bytechef.ai.copilot.repository.converter.MapToPGObjectConverter;
import com.bytechef.ai.copilot.repository.converter.PGObjectToListDoubleConverter;
import com.bytechef.ai.copilot.repository.converter.PGobjectToMapConverter;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Arrays;
import java.util.List;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jdbc.repository.config.AbstractJdbcConfiguration;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
public class JdbcConfiguration extends AbstractJdbcConfiguration {

    private final ObjectMapper objectMapper;

    @SuppressFBWarnings("EI2")
    public JdbcConfiguration(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    protected List<?> userConverters() {
        // TODO Use JsonUtils directly
        return Arrays.asList(
            new MapToPGObjectConverter(objectMapper),
            new PGobjectToMapConverter(objectMapper),
            new ListDoubleToPGObjectConverter(),
            new PGObjectToListDoubleConverter());
    }
}
