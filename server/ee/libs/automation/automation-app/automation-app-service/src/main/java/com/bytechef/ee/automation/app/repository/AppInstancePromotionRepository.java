/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.repository;

import com.bytechef.ee.automation.app.domain.AppInstancePromotion;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Repository
public interface AppInstancePromotionRepository extends ListCrudRepository<AppInstancePromotion, Long> {

    @Query("SELECT * FROM app_instance_promotion WHERE status IN (0, 1) ORDER BY id")
    List<AppInstancePromotion> findAllOpen();

    @Query("""
        SELECT * FROM app_instance_promotion
        WHERE target_app_instance_id = :targetAppInstanceId AND status IN (0, 1)
        """)
    Optional<AppInstancePromotion> findOpenByTargetAppInstanceId(
        @Param("targetAppInstanceId") long targetAppInstanceId);

    @Query("""
        SELECT * FROM app_instance_promotion
        WHERE target_app_instance_id = :targetAppInstanceId
        ORDER BY id DESC
        LIMIT 1
        """)
    Optional<AppInstancePromotion> findLatestByTargetAppInstanceId(
        @Param("targetAppInstanceId") long targetAppInstanceId);

    @Query("""
        SELECT * FROM app_instance_promotion
        WHERE target_app_instance_id = :targetAppInstanceId AND status = 2
        ORDER BY id DESC
        LIMIT 1
        """)
    Optional<AppInstancePromotion> findLatestCompletedByTargetAppInstanceId(
        @Param("targetAppInstanceId") long targetAppInstanceId);

    @Query("SELECT * FROM app_instance_promotion WHERE id = :id FOR UPDATE")
    Optional<AppInstancePromotion> lockById(@Param("id") long id);
}
