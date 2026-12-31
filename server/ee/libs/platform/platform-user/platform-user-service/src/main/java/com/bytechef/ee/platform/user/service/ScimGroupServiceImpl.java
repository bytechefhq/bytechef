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
import com.bytechef.ee.platform.user.event.ScimGroupsChangedEvent;
import com.bytechef.ee.platform.user.repository.ScimGroupRepository;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.Gatherers;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class ScimGroupServiceImpl implements ScimGroupService {

    private static final Logger log = LoggerFactory.getLogger(ScimGroupServiceImpl.class);

    private static final int BATCH_SIZE = 1000;

    private final ApplicationEventPublisher applicationEventPublisher;
    private final ScimGroupRepository scimGroupRepository;

    @SuppressFBWarnings("EI")
    public ScimGroupServiceImpl(
        ApplicationEventPublisher applicationEventPublisher, ScimGroupRepository scimGroupRepository) {

        this.applicationEventPublisher = applicationEventPublisher;
        this.scimGroupRepository = scimGroupRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public long countGroups(long identityProviderId) {
        return scimGroupRepository.countByIdentityProviderId(identityProviderId);
    }

    @Override
    public ScimGroupUpdate create(long identityProviderId, ScimGroupContent scimGroupContent) {
        ScimGroup scimGroup = new ScimGroup();

        scimGroup.setDisplayName(scimGroupContent.displayName());
        scimGroup.setExternalId(scimGroupContent.externalId());
        scimGroup.setIdentityProviderId(identityProviderId);

        ScimGroup savedScimGroup = scimGroupRepository.save(scimGroup);

        return updateMembers(savedScimGroup, Set.of(), scimGroupContent.memberIds());
    }

    @Override
    public boolean delete(long identityProviderId, long id) {
        boolean deleted = scimGroupRepository.deleteByIdentityProviderIdAndId(identityProviderId, id) > 0;

        if (deleted) {
            applicationEventPublisher.publishEvent(new ScimGroupsChangedEvent(identityProviderId, true));
        }

        return deleted;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ScimGroup> fetchGroup(long identityProviderId, long id) {
        return scimGroupRepository.findByIdentityProviderIdAndId(identityProviderId, id);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ScimGroup> fetchGroupByDisplayName(long identityProviderId, String displayName) {
        return scimGroupRepository.findByIdentityProviderIdAndDisplayNameKey(
            identityProviderId, ScimGroup.toDisplayNameKey(displayName));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ScimGroup> getGroups(long identityProviderId, Pageable pageable) {
        return scimGroupRepository.findAllByIdentityProviderId(identityProviderId, pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ScimGroup> getGroupsByExternalId(long identityProviderId, String externalId) {
        return scimGroupRepository.findAllByIdentityProviderIdAndExternalIdOrderById(identityProviderId, externalId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ScimGroupSummary> getGroupSummaries(long identityProviderId) {
        return scimGroupRepository.findAllSummaries(identityProviderId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ScimGroupMember> getMembers(long identityProviderId, Collection<Long> ids) {
        return ids.isEmpty() ? List.of() : scimGroupRepository.findAllMembers(identityProviderId, ids);
    }

    @Override
    public Optional<ScimGroupUpdate> update(
        long identityProviderId, long id, UnaryOperator<ScimGroupContent> scimGroupContentOperator) {

        return scimGroupRepository.findByIdentityProviderIdAndIdForUpdate(identityProviderId, id)
            .map(scimGroup -> update(scimGroup, scimGroupContentOperator));
    }

    private static List<List<Long>> toBatches(Collection<Long> userIds) {
        return userIds.stream()
            .gather(Gatherers.windowFixed(BATCH_SIZE))
            .toList();
    }

    private static @Nullable Long toUserId(String memberId) {
        try {
            Long userId = Long.valueOf(memberId);

            return memberId.equals(userId.toString()) ? userId : null;
        } catch (NumberFormatException numberFormatException) {
            return null;
        }
    }

    private ScimGroupUpdate update(ScimGroup scimGroup, UnaryOperator<ScimGroupContent> scimGroupContentOperator) {
        Set<String> memberIds = scimGroupRepository.findMemberUserIds(scimGroup.getId())
            .stream()
            .map(String::valueOf)
            .collect(Collectors.toUnmodifiableSet());

        ScimGroupContent scimGroupContent = scimGroupContentOperator.apply(
            new ScimGroupContent(scimGroup.getDisplayName(), scimGroup.getExternalId(), memberIds));

        ScimGroupUpdate scimGroupUpdate = updateMembers(scimGroup, memberIds, scimGroupContent.memberIds());

        boolean membersChanged = scimGroupUpdate.addedMembers() > 0 || scimGroupUpdate.removedMembers() > 0;

        if (membersChanged) {
            applicationEventPublisher.publishEvent(
                new ScimGroupsChangedEvent(scimGroup.getIdentityProviderId(), false));
        }

        boolean changed = membersChanged ||
            !Objects.equals(scimGroup.getDisplayName(), scimGroupContent.displayName()) ||
            !Objects.equals(scimGroup.getExternalId(), scimGroupContent.externalId());

        if (!changed) {
            return scimGroupUpdate;
        }

        scimGroup.setDisplayName(scimGroupContent.displayName());
        scimGroup.setExternalId(scimGroupContent.externalId());

        return new ScimGroupUpdate(
            scimGroupRepository.save(scimGroup), scimGroupUpdate.addedMembers(), scimGroupUpdate.removedMembers(),
            scimGroupUpdate.skippedMembers());
    }

    private ScimGroupUpdate updateMembers(
        ScimGroup scimGroup, Set<String> currentMemberIds, Set<String> memberIds) {

        long id = scimGroup.getId();
        Set<Long> addedUserIds = new HashSet<>();
        int requestedMembers = 0;

        for (String memberId : memberIds) {
            if (!currentMemberIds.contains(memberId)) {
                Long userId = toUserId(memberId);

                requestedMembers++;

                if (userId != null) {
                    addedUserIds.add(userId);
                }
            }
        }

        List<Long> removedUserIds = currentMemberIds.stream()
            .filter(memberId -> !memberIds.contains(memberId))
            .map(Long::valueOf)
            .toList();

        int addedMembers = 0;
        int removedMembers = 0;

        for (List<Long> userIds : toBatches(addedUserIds)) {
            addedMembers += scimGroupRepository.insertMembers(scimGroup.getIdentityProviderId(), id, userIds);
        }

        for (List<Long> userIds : toBatches(removedUserIds)) {
            removedMembers += scimGroupRepository.deleteMembers(id, userIds);
        }

        int skippedMembers = requestedMembers - addedMembers;

        if (skippedMembers > 0) {
            log.warn(
                "Skipped {} members of SCIM group {} that are not users of identity provider {}", skippedMembers, id,
                scimGroup.getIdentityProviderId());
        }

        return new ScimGroupUpdate(scimGroup, addedMembers, removedMembers, skippedMembers);
    }
}
