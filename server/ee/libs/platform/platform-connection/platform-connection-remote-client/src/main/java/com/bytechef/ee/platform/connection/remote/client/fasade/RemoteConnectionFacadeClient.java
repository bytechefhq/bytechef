/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.connection.remote.client.fasade;

import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.dto.ConnectionDTO;
import com.bytechef.platform.connection.facade.ConnectionFacade;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.tag.domain.Tag;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
public class RemoteConnectionFacadeClient implements ConnectionFacade {

    @Override
    public void checkDeletable(Long id) {
        throw new UnsupportedOperationException();
    }

    @Override
    public long create(ConnectionDTO connectionDTO, PlatformType type) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void delete(Long id) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void delete(Long id, Runnable releaseReferences) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean isConnectionUsed(long id) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Integer executeConnectionRefresh(Long connectionId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public ConnectionDTO getConnection(Long id) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<ConnectionDTO> getConnections(List<Long> connectionIds, PlatformType type) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<ConnectionDTO> getConnections(
        String componentName, Integer connectionVersion, List<Long> connectionIds, Long tagId, Long environmentId,
        PlatformType type) {

        throw new UnsupportedOperationException();
    }

    @Override
    public List<ConnectionDTO> toConnectionDTOs(List<Connection> connections) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<Tag> getConnectionTags(PlatformType type) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Map<String, ?> getReauthorizationParameters(long id, String componentName, int connectionVersion) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void update(long id, List<Tag> tags) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void update(long id, String name, List<Tag> tags, int version) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void update(long id, String name, Map<String, ?> connectionParameters, List<Tag> tags, int version) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void replaceAuthorizationParameters(long id, Map<String, ?> parameters) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void replaceAuthorizationParameters(long id, Map<String, ?> parameters, int version) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void updateCredentials(long id, Map<String, ?> parameters, int version) {
        throw new UnsupportedOperationException();
    }
}
