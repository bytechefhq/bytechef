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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class AppIcons {

    private static final Logger log = LoggerFactory.getLogger(AppIcons.class);

    private AppIcons() {
    }

    static Optional<AppIconDTO> read(App app, AppFileStorage appFileStorage) {
        FileEntry icon = app.getIcon();

        if (icon == null) {
            return Optional.empty();
        }

        try {
            byte[] content = appFileStorage.readIcon(icon);

            AppIconType iconType = AppIconType.detect(content);

            return Optional.of(new AppIconDTO(content, iconType.getContentType()));
        } catch (RuntimeException exception) {
            log.warn("The icon of app {} could not be read", app.getId(), exception);

            throw exception;
        }
    }
}
