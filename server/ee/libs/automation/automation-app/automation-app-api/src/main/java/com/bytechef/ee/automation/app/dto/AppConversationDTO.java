/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.dto;

import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record AppConversationDTO(String id, List<AppConversationMessageDTO> messages) {

    public AppConversationDTO {
        messages = List.copyOf(messages);
    }
}
