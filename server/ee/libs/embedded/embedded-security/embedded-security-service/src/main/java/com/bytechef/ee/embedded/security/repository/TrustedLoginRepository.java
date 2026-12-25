/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.security.repository;

import com.bytechef.ee.embedded.security.domain.TrustedLogin;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.stereotype.Repository;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Repository
@ConditionalOnEEVersion
public interface TrustedLoginRepository extends ListCrudRepository<TrustedLogin, Long> {

    List<TrustedLogin> findAllByEnvironmentOrderByName(int environment);

    Optional<TrustedLogin> findByIssuerUriAndEnvironment(String issuerUri, int environment);
}
