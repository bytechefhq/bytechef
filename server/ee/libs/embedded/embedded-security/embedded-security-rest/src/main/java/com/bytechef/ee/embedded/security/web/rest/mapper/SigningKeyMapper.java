/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.security.web.rest.mapper;

import com.bytechef.ee.embedded.security.domain.SigningKey;
import com.bytechef.ee.embedded.security.web.rest.mapper.config.EmbeddedSecurityMapperSpringConfig;
import com.bytechef.ee.embedded.security.web.rest.model.SigningKeyModel;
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
public interface SigningKeyMapper extends Converter<SigningKey, SigningKeyModel> {

    @Override
    @Mapping(target = "environmentId", source = "environment")
    SigningKeyModel convert(SigningKey signingKey);

    @InheritInverseConfiguration
    @DelegatingConverter
    @Mapping(target = "environment", source = "environmentId")
    @Mapping(target = "publicKey", ignore = true)
    @Mapping(target = "type", ignore = true)
    @Mapping(target = "userId", ignore = true)
    SigningKey invertConvert(SigningKeyModel signingKeyModel);
}
