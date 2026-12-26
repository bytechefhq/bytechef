/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.repository;

import com.bytechef.ee.ai.hub.domain.AiHubChatChangeConsent;
import org.springframework.data.repository.CrudRepository;
import org.springframework.stereotype.Repository;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Repository
public interface AiHubChatChangeConsentRepository extends CrudRepository<AiHubChatChangeConsent, Long> {

    boolean existsByChatIdAndResourceTypeAndResourceId(long chatId, String resourceType, String resourceId);
}
