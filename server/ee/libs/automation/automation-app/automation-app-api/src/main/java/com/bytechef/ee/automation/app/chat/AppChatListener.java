/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import com.bytechef.ee.automation.app.dto.AppConversationMessageDTO;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppChatListener {

    void onSnapshot(AppConversationMessageDTO answer);

    void onText(int offset, String text);

    void onWorking();

    void onEnd(AppConversationMessageDTO answer);

    void onClose();
}
