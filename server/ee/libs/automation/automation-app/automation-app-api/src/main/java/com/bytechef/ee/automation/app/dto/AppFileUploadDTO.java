/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.dto;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record AppFileUploadDTO(String uploadId, String name, long size, String type, boolean isPicture) {

    @Override
    public String toString() {
        return "AppFileUploadDTO[hidden]";
    }
}
