/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.connected.user.search;

import com.bytechef.ee.embedded.configuration.search.EmbeddedSearchAssetProvider;
import com.bytechef.ee.embedded.configuration.search.EmbeddedSearchAssetType;
import com.bytechef.ee.embedded.connected.user.domain.ConnectedUser;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.List;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
class ConnectedUserSearchAssetProvider implements EmbeddedSearchAssetProvider {

    private final ConnectedUserService connectedUserService;

    ConnectedUserSearchAssetProvider(ConnectedUserService connectedUserService) {
        this.connectedUserService = connectedUserService;
    }

    @Override
    public List<ConnectedUserSearchResult> search(String query, int limit, @Nullable Long environmentId) {
        Environment environment = environmentId == null ? null : Environment.values()[environmentId.intValue()];

        return connectedUserService
            .getConnectedUsers(environment, StringUtils.trimToNull(query), null, null, null, null, 0)
            .stream()
            .limit(limit)
            .map(connectedUser -> new ConnectedUserSearchResult(
                connectedUser.getId(), getName(connectedUser), connectedUser.getEmail()))
            .toList();
    }

    @Override
    public EmbeddedSearchAssetType getAssetType() {
        return EmbeddedSearchAssetType.CONNECTED_USER;
    }

    @Override
    public String getViewScope() {
        return "CONNECTED_USER_VIEW";
    }

    private static String getName(ConnectedUser connectedUser) {
        String name = connectedUser.getName();

        return StringUtils.isBlank(name) ? connectedUser.getExternalId() : name;
    }
}
