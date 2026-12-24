/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.security.web.rest.mapper;

import com.bytechef.ee.embedded.security.domain.TrustedLogin;
import com.bytechef.ee.embedded.security.web.rest.mapper.config.EmbeddedSecurityMapperSpringConfig;
import com.bytechef.ee.embedded.security.web.rest.model.TrustedLoginModel;
import org.mapstruct.InheritInverseConfiguration;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.extensions.spring.DelegatingConverter;
import org.springframework.core.convert.converter.Converter;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Mapper(config = EmbeddedSecurityMapperSpringConfig.class)
public interface TrustedLoginMapper extends Converter<TrustedLogin, TrustedLoginModel> {

    @Override
    @Mapping(target = "environmentId", source = "environment")
    TrustedLoginModel convert(TrustedLogin trustedLogin);

    @InheritInverseConfiguration
    @DelegatingConverter
    @Mapping(target = "environment", source = "environmentId")
    TrustedLogin invertConvert(TrustedLoginModel trustedLoginModel);
}
