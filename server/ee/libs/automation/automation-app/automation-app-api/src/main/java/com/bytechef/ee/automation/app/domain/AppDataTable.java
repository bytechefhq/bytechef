/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.domain;

import com.bytechef.commons.util.JsonUtils;
import java.time.Instant;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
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
 * A data table an app instance may reach under a key, with the operations it may run, the column that holds the row
 * owner, the columns it may write and the values the server sets itself.
 *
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

    @Column
    private int operations;

    @Column("owner_column")
    private @Nullable String ownerColumn;

    @Column("server_set_values")
    private String serverSetValues = "{}";

    @Version
    private int version;

    @Column("writable_columns")
    private String writableColumns = "[]";

    public AppDataTable() {
    }

    public AppDataTable(
        long appInstanceId, String key, long dataTableId, Set<AppDataTableOperation> operations,
        @Nullable String ownerColumn, List<String> writableColumns,
        Map<String, AppServerSetValue> serverSetValues) {

        setAppInstanceId(appInstanceId);
        setKey(key);
        setDataTableId(dataTableId);
        setOperations(operations);
        setOwnerColumn(ownerColumn);
        setWritableColumns(writableColumns);
        setServerSetValues(serverSetValues);
    }

    public boolean allows(AppDataTableOperation operation) {
        return (operations & (1 << operation.ordinal())) != 0;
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

    public Set<AppDataTableOperation> getOperations() {
        Set<AppDataTableOperation> result = EnumSet.noneOf(AppDataTableOperation.class);

        for (AppDataTableOperation operation : AppDataTableOperation.values()) {
            if (allows(operation)) {
                result.add(operation);
            }
        }

        return Collections.unmodifiableSet(result);
    }

    public void setOperations(Set<AppDataTableOperation> operations) {
        int bits = 0;

        for (AppDataTableOperation operation : operations) {
            bits |= 1 << operation.ordinal();
        }

        this.operations = bits;
    }

    public @Nullable String getOwnerColumn() {
        return ownerColumn;
    }

    public void setOwnerColumn(@Nullable String ownerColumn) {
        this.ownerColumn = ownerColumn;
    }

    public Map<String, AppServerSetValue> getServerSetValues() {
        return Collections.unmodifiableMap(JsonUtils.readMap(serverSetValues, AppServerSetValue.class));
    }

    public void setServerSetValues(Map<String, AppServerSetValue> serverSetValues) {
        this.serverSetValues = JsonUtils.write(serverSetValues);
    }

    public int getVersion() {
        return version;
    }

    public void setVersion(int version) {
        this.version = version;
    }

    public List<String> getWritableColumns() {
        return JsonUtils.readList(writableColumns, String.class);
    }

    public void setWritableColumns(List<String> writableColumns) {
        this.writableColumns = JsonUtils.write(writableColumns);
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
