/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.data.table.configuration.domain;

import java.time.Instant;
import java.util.Objects;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * @author Ivica Cardic
 */
@Table("data_table_file")
public class DataTableFile {

    @Id
    private Long id;

    @Column("data_table_id")
    private long dataTableId;

    @Column("environment_id")
    private long environmentId;

    @Column("column_name")
    private String columnName;

    @Column
    private String name;

    @Column("mime_type")
    private String mimeType;

    @Column("size_bytes")
    private long sizeBytes;

    @Column
    private boolean picture;

    @Column
    private int state;

    @Column("upload_id")
    private String uploadId;

    @Column("storage_name")
    private String storageName;

    @Column("uploaded_by")
    private long uploadedBy;

    @Column("app_instance_id")
    private long appInstanceId;

    @CreatedDate
    @Column("created_date")
    private Instant createdDate;

    @CreatedBy
    @Column("created_by")
    private String createdBy;

    public DataTableFile() {
    }

    @Override
    public boolean equals(Object object) {
        if (!(object instanceof DataTableFile dataTableFile)) {
            return false;
        }

        return Objects.equals(id, dataTableFile.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public long getDataTableId() {
        return dataTableId;
    }

    public void setDataTableId(long dataTableId) {
        this.dataTableId = dataTableId;
    }

    public long getEnvironmentId() {
        return environmentId;
    }

    public void setEnvironmentId(long environmentId) {
        this.environmentId = environmentId;
    }

    public String getColumnName() {
        return columnName;
    }

    public void setColumnName(String columnName) {
        this.columnName = columnName;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getMimeType() {
        return mimeType;
    }

    public void setMimeType(String mimeType) {
        this.mimeType = mimeType;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public void setSizeBytes(long sizeBytes) {
        this.sizeBytes = sizeBytes;
    }

    public boolean isPicture() {
        return picture;
    }

    public void setPicture(boolean picture) {
        this.picture = picture;
    }

    public DataTableFileState getState() {
        return DataTableFileState.values()[state];
    }

    public void setState(DataTableFileState state) {
        this.state = state.ordinal();
    }

    public String getUploadId() {
        return uploadId;
    }

    public void setUploadId(String uploadId) {
        this.uploadId = uploadId;
    }

    public String getStorageName() {
        return storageName;
    }

    public void setStorageName(String storageName) {
        this.storageName = storageName;
    }

    public long getUploadedBy() {
        return uploadedBy;
    }

    public void setUploadedBy(long uploadedBy) {
        this.uploadedBy = uploadedBy;
    }

    public long getAppInstanceId() {
        return appInstanceId;
    }

    public void setAppInstanceId(long appInstanceId) {
        this.appInstanceId = appInstanceId;
    }

    public Instant getCreatedDate() {
        return createdDate;
    }

    public void setCreatedDate(Instant createdDate) {
        this.createdDate = createdDate;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(String createdBy) {
        this.createdBy = createdBy;
    }

    @Override
    public String toString() {
        return "DataTableFile{" +
            "id=" + id +
            ", dataTableId=" + dataTableId +
            ", environmentId=" + environmentId +
            ", columnName='" + columnName + '\'' +
            ", name='" + name + '\'' +
            ", mimeType='" + mimeType + '\'' +
            ", sizeBytes=" + sizeBytes +
            ", picture=" + picture +
            ", state=" + state +
            ", uploadedBy=" + uploadedBy +
            ", appInstanceId=" + appInstanceId +
            ", createdDate=" + createdDate +
            ", createdBy='" + createdBy + '\'' +
            '}';
    }
}
