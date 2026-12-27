/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.dto.AppIconDTO;
import com.bytechef.ee.automation.app.file.storage.AppFileStorage;
import com.bytechef.file.storage.domain.FileEntry;
import java.util.Optional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class AppIcons {

    private AppIcons() {
    }

    static Optional<AppIconDTO> read(App app, AppFileStorage appFileStorage) {
        FileEntry icon = app.getIcon();

        if (icon == null) {
            return Optional.empty();
        }

        byte[] content = appFileStorage.readIcon(icon);

        AppIconType iconType = AppIconType.detect(content);

        return Optional.of(new AppIconDTO(content, iconType.getContentType()));
    }
}
