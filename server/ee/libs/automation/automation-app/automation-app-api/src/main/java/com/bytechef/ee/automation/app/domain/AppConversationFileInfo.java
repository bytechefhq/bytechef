/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.domain;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record AppConversationFileInfo(String publicId, long messageId, String name, long size, int type) {

    public AppConversationFileType getFileType() {
        return AppConversationFileType.values()[type];
    }
}
