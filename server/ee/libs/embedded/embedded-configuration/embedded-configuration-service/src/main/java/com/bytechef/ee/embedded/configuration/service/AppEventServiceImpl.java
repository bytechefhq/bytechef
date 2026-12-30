/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.service;

import com.bytechef.commons.util.OptionalUtils;
import com.bytechef.ee.embedded.configuration.domain.AppEvent;
import com.bytechef.ee.embedded.configuration.exception.AppEventErrorType;
import com.bytechef.ee.embedded.configuration.repository.AppEventRepository;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.commons.lang3.Validate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class AppEventServiceImpl implements AppEventService {

    private static final Logger log = LoggerFactory.getLogger(AppEventServiceImpl.class);
    private static final int MAX_NAME_LENGTH = 256;
    private static final Pattern NAME_PATTERN = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]*");

    private final AppEventRepository appEventRepository;

    public AppEventServiceImpl(AppEventRepository appEventRepository) {
        this.appEventRepository = appEventRepository;
    }

    @Override
    public AppEvent create(AppEvent appEvent) {
        Assert.notNull(appEvent, "'appEvent' must not be null");
        Assert.isTrue(appEvent.getId() == null, "'id' must be null");
        Assert.notNull(appEvent.getName(), "'name' must not be null");
        Assert.notNull(appEvent.getSchema(), "'schema' must not be null");

        validateName(appEvent.getName());

        return save(appEvent);
    }

    @Override
    public boolean delete(long id) {
        if (!appEventRepository.existsById(id)) {
            return false;
        }

        appEventRepository.deleteById(id);

        return true;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AppEvent> fetchAppEvent(String name) {
        return appEventRepository.findByName(name);
    }

    @Override
    @Transactional(readOnly = true)
    public AppEvent getAppEvent(long id) {
        return OptionalUtils.get(appEventRepository.findById(id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppEvent> getAppEvents() {
        return appEventRepository.findAll(Sort.by(Sort.Order.asc("name")));
    }

    @Override
    public AppEvent update(AppEvent appEvent) {
        Assert.notNull(appEvent, "'appEvent' must not be null");

        AppEvent curAppEvent = getAppEvent(Validate.notNull(appEvent.getId(), "id"));

        String name = Validate.notNull(appEvent.getName(), "name");

        if (!name.equals(curAppEvent.getName())) {
            validateName(name);
        }

        curAppEvent.setName(name);
        curAppEvent.setSchema(appEvent.getSchema());
        curAppEvent.setVersion(appEvent.getVersion());

        return save(curAppEvent);
    }

    private AppEvent save(AppEvent appEvent) {
        try {
            return appEventRepository.save(appEvent);
        } catch (DuplicateKeyException duplicateKeyException) {
            // The conflict is logged and not passed on as the cause, because the API shows the message of the deepest
            // cause.
            log.warn("An app event name was used by two requests at the same time", duplicateKeyException);

            throw new ConfigurationException(
                getNameAlreadyUsedMessage(appEvent.getName()), AppEventErrorType.NAME_ALREADY_USED);
        }
    }

    private void validateName(String name) {
        Matcher matcher = NAME_PATTERN.matcher(name);

        if (name.length() > MAX_NAME_LENGTH || !matcher.matches()) {
            throw new ConfigurationException(
                ("App event name must start with a letter or a digit, contain only letters, digits, '.', '_' and " +
                    "'-', and be at most %d characters long").formatted(MAX_NAME_LENGTH),
                AppEventErrorType.INVALID_NAME);
        }

        Optional<AppEvent> appEventOptional = appEventRepository.findByName(name);

        if (appEventOptional.isPresent()) {
            throw new ConfigurationException(
                getNameAlreadyUsedMessage(name), AppEventErrorType.NAME_ALREADY_USED);
        }
    }

    private static String getNameAlreadyUsedMessage(String name) {
        return "App event name '%s' is already used".formatted(name);
    }
}
