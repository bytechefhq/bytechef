/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.service;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AiHubChatChangeConsentService {

    void allowChange(long chatId, String resourceType, String resourceId);

    boolean isChangeAllowed(long chatId, String resourceType, String resourceId);
}
