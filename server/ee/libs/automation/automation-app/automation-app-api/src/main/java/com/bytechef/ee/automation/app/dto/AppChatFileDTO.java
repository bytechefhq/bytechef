/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.dto;

import com.bytechef.ee.automation.app.domain.AppConversationFile;
import com.bytechef.ee.automation.app.domain.AppConversationFileInfo;
import com.bytechef.ee.automation.app.domain.AppConversationFileType;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record AppChatFileDTO(String id, String name, long size, AppConversationFileType type) {

    public AppChatFileDTO(AppConversationFile appConversationFile) {
        this(
            appConversationFile.getPublicId(), appConversationFile.getName(), appConversationFile.getSize(),
            appConversationFile.getType());
    }

    public AppChatFileDTO(AppConversationFileInfo appConversationFileInfo) {
        this(
            appConversationFileInfo.publicId(), appConversationFileInfo.name(), appConversationFileInfo.size(),
            appConversationFileInfo.getFileType());
    }
}
