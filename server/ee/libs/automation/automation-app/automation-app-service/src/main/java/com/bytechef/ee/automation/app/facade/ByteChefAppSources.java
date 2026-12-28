/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDTO;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacade;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class ByteChefAppSources {

    private ByteChefAppSources() {
    }

    static ByteChefAppSourceDTO toByteChefAppSourceDTO(
        App app, AppInstance appInstance, ByteChefAppSourceContent content, @Nullable String publicUrl,
        ObjectProvider<DataTableFileFacade> dataTableFileFacadeProvider, UserService userService) {

        return new ByteChefAppSourceDTO(
            content.toText(), content.getSha256(), app.getName(), appInstance.getEnvironment(),
            fetchOwnerName(app, userService), publicUrl, getMaxFileSizeBytes(dataTableFileFacadeProvider),
            app.getIcon() != null);
    }

    private static @Nullable String fetchOwnerName(App app, UserService userService) {
        Long ownerUserId = app.getOwnerUserId();

        if (ownerUserId == null) {
            return null;
        }

        Optional<User> user = userService.fetchUser(ownerUserId);

        return user.map(ByteChefAppSources::getName)
            .orElse(null);
    }

    static long getMaxFileSizeBytes(ObjectProvider<DataTableFileFacade> dataTableFileFacadeProvider) {
        DataTableFileFacade dataTableFileFacade = dataTableFileFacadeProvider.getIfAvailable();

        return dataTableFileFacade == null ? 0 : Math.max(0, dataTableFileFacade.getMaxFileSizeBytes());
    }

    private static String getName(User user) {
        String name = Stream.of(user.getFirstName(), user.getLastName())
            .filter(StringUtils::isNotBlank)
            .collect(Collectors.joining(" "));

        return name.isEmpty() ? user.getLogin() : name;
    }
}
