/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.service;

import com.bytechef.ee.platform.user.domain.ScimGroup;
import com.bytechef.ee.platform.user.domain.ScimGroupContent;
import com.bytechef.ee.platform.user.domain.ScimGroupMember;
import com.bytechef.ee.platform.user.domain.ScimGroupSummary;
import com.bytechef.ee.platform.user.domain.ScimGroupUpdate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ScimGroupService {

    long countGroups(long identityProviderId);

    ScimGroupUpdate create(long identityProviderId, ScimGroupContent scimGroupContent);

    boolean delete(long identityProviderId, long id);

    Optional<ScimGroup> fetchGroup(long identityProviderId, long id);

    Optional<ScimGroup> fetchGroupByDisplayName(long identityProviderId, String displayName);

    Page<ScimGroup> getGroups(long identityProviderId, Pageable pageable);

    List<ScimGroup> getGroupsByExternalId(long identityProviderId, String externalId);

    List<ScimGroupSummary> getGroupSummaries(long identityProviderId);

    List<ScimGroupMember> getMembers(long identityProviderId, Collection<Long> ids);

    Optional<ScimGroupUpdate> update(
        long identityProviderId, long id, UnaryOperator<ScimGroupContent> scimGroupContentOperator);
}
