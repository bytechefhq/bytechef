/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.dto;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppFileUploadDTOTest {

    @Test
    void testUploadIdIsNotPrinted() {
        AppFileUploadDTO appFileUpload = new AppFileUploadDTO("upload-1", "photo.png", 5, "image/png", true);

        assertThat(String.valueOf(appFileUpload)).isEqualTo("AppFileUploadDTO[hidden]");
    }
}
