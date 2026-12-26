/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.repository;

import com.bytechef.ee.automation.app.domain.AppDataTable;
import java.util.Collection;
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
public interface AppDataTableRepository extends ListCrudRepository<AppDataTable, Long> {

    List<AppDataTable> findAllByAppInstanceIdOrderById(long appInstanceId);

    List<AppDataTable> findAllByAppInstanceIdInOrderById(Collection<Long> appInstanceIds);

    List<AppDataTable> findAllByAppInstanceIdAndKeyOrderById(long appInstanceId, String key);

    Optional<AppDataTable> findByAppInstanceIdAndKeyAndNeedHash(long appInstanceId, String key, String needHash);
}
