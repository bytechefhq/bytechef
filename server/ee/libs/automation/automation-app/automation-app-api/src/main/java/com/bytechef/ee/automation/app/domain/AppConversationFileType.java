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
public enum AppConversationFileType {

    JPEG("jpg", "image/jpeg", true),
    PNG("png", "image/png", true),
    TEXT("txt", "text/plain", false),
    CSV("csv", "text/csv", false);

    private final String extension;
    private final String mimeType;
    private final boolean picture;

    AppConversationFileType(String extension, String mimeType, boolean picture) {
        this.extension = extension;
        this.mimeType = mimeType;
        this.picture = picture;
    }

    public String getExtension() {
        return extension;
    }

    public String getMimeType() {
        return mimeType;
    }

    public boolean isPicture() {
        return picture;
    }
}
