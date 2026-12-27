/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.security.web.rest;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.ee.embedded.security.domain.TrustedLogin;
import com.bytechef.ee.embedded.security.facade.TrustedLoginFacade;
import com.bytechef.ee.embedded.security.web.rest.model.TrustedLoginModel;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.springframework.core.convert.ConversionService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@RestController
@RequestMapping("${openapi.openAPIDefinition.base-path.embedded:}/internal")
@ConditionalOnCoordinator
@ConditionalOnEEVersion
public class TrustedLoginApiController implements TrustedLoginApi {

    private final ConversionService conversionService;
    private final TrustedLoginFacade trustedLoginFacade;

    @SuppressFBWarnings("EI")
    public TrustedLoginApiController(ConversionService conversionService, TrustedLoginFacade trustedLoginFacade) {
        this.conversionService = conversionService;
        this.trustedLoginFacade = trustedLoginFacade;
    }

    @Override
    public ResponseEntity<TrustedLoginModel> createTrustedLogin(TrustedLoginModel trustedLoginModel) {
        if (trustedLoginModel.getEnvironmentId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "environmentId is required");
        }

        TrustedLogin trustedLogin = conversionService.convert(trustedLoginModel, TrustedLogin.class);

        return ResponseEntity.ok(toTrustedLoginModel(trustedLoginFacade.create(trustedLogin)));
    }

    @Override
    public ResponseEntity<Void> deleteTrustedLogin(Long id) {
        trustedLoginFacade.delete(id);

        return ResponseEntity.noContent()
            .build();
    }

    @Override
    public ResponseEntity<TrustedLoginModel> getTrustedLogin(Long id) {
        return ResponseEntity.ok(toTrustedLoginModel(trustedLoginFacade.getTrustedLogin(id)));
    }

    @Override
    public ResponseEntity<List<TrustedLoginModel>> getTrustedLogins(Long environmentId) {
        return ResponseEntity.ok(
            CollectionUtils.map(trustedLoginFacade.getTrustedLogins(environmentId), this::toTrustedLoginModel));
    }

    @Override
    public ResponseEntity<TrustedLoginModel> updateTrustedLogin(Long id, TrustedLoginModel trustedLoginModel) {
        TrustedLogin trustedLogin = conversionService.convert(trustedLoginModel.id(id), TrustedLogin.class);

        return ResponseEntity.ok(toTrustedLoginModel(trustedLoginFacade.update(trustedLogin)));
    }

    private TrustedLoginModel toTrustedLoginModel(TrustedLogin trustedLogin) {
        return conversionService.convert(trustedLogin, TrustedLoginModel.class);
    }
}
