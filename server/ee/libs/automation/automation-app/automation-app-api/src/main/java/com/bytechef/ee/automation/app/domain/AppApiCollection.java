/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.domain;

import com.bytechef.commons.util.JsonUtils;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.jdbc.core.mapping.AggregateReference;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Table("app_api_collection")
public class AppApiCollection {

    @Column("api_collection_id")
    private Long apiCollectionId;

    @Column("app_instance_id")
    private AggregateReference<AppInstance, Long> appInstanceId;

    @Id
    private Long id;

    @Column
    private String key;

    @Column
    private String need = "{}";

    @Column("need_hash")
    private String needHash;

    @Version
    private int version;

    public AppApiCollection() {
    }

    public Long getApiCollectionId() {
        return apiCollectionId;
    }

    public void setApiCollectionId(Long apiCollectionId) {
        this.apiCollectionId = apiCollectionId;
    }

    public List<String> getEndpoints() {
        Map<String, ?> needMap = readNeed();

        return toStrings(needMap.get("endpoints"));
    }

    public String getKey() {
        return key;
    }

    public void setKey(String key) {
        this.key = key;
    }

    public Long getAppInstanceId() {
        return appInstanceId.getId();
    }

    public void setAppInstanceId(Long appInstanceId) {
        this.appInstanceId = AggregateReference.to(appInstanceId);
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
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

    public int getVersion() {
        return version;
    }

    public void setVersion(int version) {
        this.version = version;
    }

    private Map<String, ?> readNeed() {
        return JsonUtils.readMap(need);
    }

    private static List<String> toStrings(@Nullable Object value) {
        if (!(value instanceof List<?> list)) {
            return List.of();
        }

        return list.stream()
            .map(String::valueOf)
            .toList();
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }

        if (!(object instanceof AppApiCollection that)) {
            return false;
        }

        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
