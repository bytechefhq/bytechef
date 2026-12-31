/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.dto.AppChatFileContentDTO;
import com.bytechef.ee.automation.app.dto.AppChatFileDTO;
import java.io.InputStream;
import java.util.OptionalLong;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppChatFileFacade {

    void deleteFile(String fileId);

    AppChatFileContentDTO getFile(String fileId);

    AppChatFileDTO uploadFile(String agentKey, String name, OptionalLong announcedLength, InputStream inputStream);
}
