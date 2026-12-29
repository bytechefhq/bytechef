/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.service;

import com.bytechef.ee.embedded.configuration.domain.TriggerSubscription;
import com.bytechef.ee.embedded.configuration.domain.TriggerSubscriptionStatus;
import com.bytechef.platform.configuration.domain.Environment;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface TriggerSubscriptionService {

    TriggerSubscription create(TriggerSubscription triggerSubscription);

    void delete(long id);

    RegistrationLeaseExtension extendRegistrationLease(
        long id, Instant registrationLeaseUntil, Instant extendedRegistrationLeaseUntil);

    Optional<TriggerSubscription> fetchTriggerSubscription(long id);

    Optional<TriggerSubscription> fetchLockedTriggerSubscription(long id);

    List<TriggerSubscription> getConnectedUserTriggerSubscriptions(long connectedUserId);

    List<TriggerSubscription> getConnectedUserTriggerSubscriptions(long connectedUserId, Environment environment);

    List<TriggerSubscription> getConnectionTriggerSubscriptions(long connectionId);

    List<TriggerSubscription> getIntegrationInstanceTriggerSubscriptions(long integrationInstanceId);

    TriggerSubscription getTriggerSubscription(long id);

    List<String> getTriggerSubscriptionComponentNames(Environment environment);

    Page<TriggerSubscription> getTriggerSubscriptions(
        Environment environment, @Nullable Long connectedUserId, @Nullable String componentName,
        @Nullable TriggerSubscriptionStatus status, int pageNumber);

    boolean isTriggerSubscriptionProjectDeployment(long projectDeploymentId);

    TriggerSubscription lockTriggerSubscription(long id);

    TriggerSubscription update(TriggerSubscription triggerSubscription);

    void updateDelivery(
        long id, Instant lastEventDate, String lastDeliveryStatus, @Nullable String lastDeliveryError);

    enum RegistrationLeaseExtension {

        EXTENDED, LOCKED, NOT_HELD
    }
}
