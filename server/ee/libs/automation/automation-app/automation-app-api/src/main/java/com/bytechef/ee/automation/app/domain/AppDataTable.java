/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.domain;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import java.time.Instant;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.annotation.Version;
import org.springframework.data.jdbc.core.mapping.AggregateReference;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Table("app_data_table")
public class AppDataTable {

    @Column("app_instance_id")
    private AggregateReference<AppInstance, Long> appInstanceId;

    @CreatedBy
    @Column("created_by")
    private String createdBy;

    @Column("created_date")
    @CreatedDate
    private Instant createdDate;

    @Column("data_table_id")
    private Long dataTableId;

    @Id
    private Long id;

    @Column
    private String key;

    @Column("last_modified_by")
    @LastModifiedBy
    private String lastModifiedBy;

    @Column("last_modified_date")
    @LastModifiedDate
    private Instant lastModifiedDate;

    @Column("linked_data_table_ids")
    private @Nullable String linkedDataTableIds;

    @Column
    private String need = "{}";

    @Column("need_hash")
    private String needHash;

    @Version
    private int version;

    public AppDataTable() {
    }

    public AppDataTable(long appInstanceId, String key, long dataTableId, String need, String needHash) {
        setAppInstanceId(appInstanceId);
        setKey(key);
        setDataTableId(dataTableId);
        setNeed(need, needHash);
    }

    public boolean allows(AppDataTableOperation operation) {
        Set<AppDataTableOperation> operations = getOperations();

        return operations.contains(operation);
    }

    public Long getAppInstanceId() {
        return appInstanceId.getId();
    }

    public void setAppInstanceId(Long appInstanceId) {
        this.appInstanceId = AggregateReference.to(appInstanceId);
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(String createdBy) {
        this.createdBy = createdBy;
    }

    public Instant getCreatedDate() {
        return createdDate;
    }

    public void setCreatedDate(Instant createdDate) {
        this.createdDate = createdDate;
    }

    public Long getDataTableId() {
        return dataTableId;
    }

    public void setDataTableId(Long dataTableId) {
        this.dataTableId = dataTableId;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getKey() {
        return key;
    }

    public void setKey(String key) {
        this.key = key;
    }

    public String getLastModifiedBy() {
        return lastModifiedBy;
    }

    public void setLastModifiedBy(String lastModifiedBy) {
        this.lastModifiedBy = lastModifiedBy;
    }

    public Instant getLastModifiedDate() {
        return lastModifiedDate;
    }

    public void setLastModifiedDate(Instant lastModifiedDate) {
        this.lastModifiedDate = lastModifiedDate;
    }

    public Map<String, Long> getLinkedDataTableIds() {
        return linkedDataTableIds == null
            ? Map.of() : Collections.unmodifiableMap(JsonUtils.readMap(linkedDataTableIds, Long.class));
    }

    public void setLinkedDataTableIds(Map<String, Long> linkedDataTableIds) {
        this.linkedDataTableIds = linkedDataTableIds.isEmpty()
            ? null : JsonUtils.write(new TreeMap<>(linkedDataTableIds));
    }

    public String getNeed() {
        return need;
    }

    public String getNeedHash() {
        return needHash;
    }

    public void setNeed(String need, String needHash) {
        this.need = need;
        this.needHash = needHash;
    }

    public Set<AppDataTableOperation> getOperations() {
        Map<String, ?> needMap = JsonUtils.readMap(need);

        Set<AppDataTableOperation> operations = EnumSet.noneOf(AppDataTableOperation.class);

        if (needMap.get("operations") instanceof List<?> operationNames) {
            for (Object operationName : operationNames) {
                operations.add(AppDataTableOperation.valueOf(String.valueOf(operationName)));
            }
        }

        return Collections.unmodifiableSet(operations);
    }

    public @Nullable String getOwnerColumn() {
        Map<String, ?> needMap = JsonUtils.readMap(need);

        Object ownerColumn = needMap.get("ownerColumn");

        return ownerColumn == null ? null : String.valueOf(ownerColumn);
    }

    public Map<String, AppServerSetValue> getServerSetValues() {
        Map<String, ?> needMap = JsonUtils.readMap(need);

        Object serverSetValues = needMap.get("serverSetValues");

        if (serverSetValues == null) {
            return Map.of();
        }

        return Collections.unmodifiableMap(
            JsonUtils.readMap(JsonUtils.write(serverSetValues), AppServerSetValue.class));
    }

    public int getVersion() {
        return version;
    }

    public void setVersion(int version) {
        this.version = version;
    }

    public List<String> getWritableColumns() {
        Map<String, ?> needMap = JsonUtils.readMap(need);

        if (!(needMap.get("writableColumns") instanceof List<?> writableColumns)) {
            return List.of();
        }

        return writableColumns.stream()
            .map(String::valueOf)
            .toList();
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }

        if (!(object instanceof AppDataTable that)) {
            return false;
        }

        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }

    @Override
    public String toString() {
        return "AppDataTable{id=" + id + ", appInstanceId=" + (appInstanceId == null ? null : appInstanceId.getId())
            + ", key='" + key + "', dataTableId=" + dataTableId + '}';
    }
}
