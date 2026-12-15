/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import com.bytechef.ee.automation.app.domain.AppDataTable;
import com.bytechef.ee.automation.app.dto.AppDataTableBindingDTO;
import com.bytechef.ee.automation.app.repository.AppDataTableRepository;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Optional;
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
public class AppDataTableServiceImpl implements AppDataTableService {

    private final AppDataTableRepository appDataTableRepository;

    @SuppressFBWarnings("EI")
    public AppDataTableServiceImpl(AppDataTableRepository appDataTableRepository) {
        this.appDataTableRepository = appDataTableRepository;
    }

    @Override
    public AppDataTable bind(long appInstanceId, AppDataTableBindingDTO binding) {
        AppDataTable appDataTable = appDataTableRepository.findByAppInstanceIdAndKey(appInstanceId, binding.key())
            .orElseGet(AppDataTable::new);

        appDataTable.setAppInstanceId(appInstanceId);
        appDataTable.setDataTableId(binding.dataTableId());
        appDataTable.setKey(binding.key());
        appDataTable.setOperations(binding.operations());
        appDataTable.setOwnerColumn(binding.ownerColumn());
        appDataTable.setServerSetValues(binding.serverSetValues());
        appDataTable.setWritableColumns(binding.writableColumns());

        return appDataTableRepository.save(appDataTable);
    }

    @Override
    public void deleteBindings(long appInstanceId) {
        appDataTableRepository.deleteAll(appDataTableRepository.findAllByAppInstanceId(appInstanceId));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AppDataTable> fetchBinding(long appInstanceId, String key) {
        return appDataTableRepository.findByAppInstanceIdAndKey(appInstanceId, key);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppDataTable> getBindings(long appInstanceId) {
        return appDataTableRepository.findAllByAppInstanceIdOrderByKey(appInstanceId);
    }

    @Override
    public boolean unbind(long appInstanceId, String key) {
        Optional<AppDataTable> binding = appDataTableRepository.findByAppInstanceIdAndKey(appInstanceId, key);

        binding.ifPresent(appDataTableRepository::delete);

        return binding.isPresent();
    }
}
