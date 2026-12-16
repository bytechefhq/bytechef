/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.web.rest.mapper.config;

import com.bytechef.ee.embedded.configuration.web.rest.adapter.EmbeddedConfigurationConversionServiceAdapter;
import com.bytechef.ee.embedded.configuration.web.rest.mapper.CredentialStoreTypeMapper;
import com.bytechef.platform.configuration.web.rest.adapter.PlatformConfigurationConversionServiceAdapter;
import com.bytechef.platform.configuration.web.rest.mapper.EnvironmentMapper;
import com.bytechef.web.rest.mapper.DateTimeMapper;
import org.mapstruct.MapperConfig;
import org.mapstruct.extensions.spring.SpringMapperConfig;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@MapperConfig(componentModel = "spring", uses = {
    CredentialStoreTypeMapper.class, EnvironmentMapper.class, DateTimeMapper.class,
    EmbeddedConfigurationConversionServiceAdapter.class, PlatformConfigurationConversionServiceAdapter.class
})
@SpringMapperConfig(
    conversionServiceAdapterPackage = "com.bytechef.ee.embedded.configuration.web.rest.adapter",
    conversionServiceAdapterClassName = "EmbeddedConfigurationConversionServiceAdapter")
public interface EmbeddedConfigurationMapperSpringConfig {
}
