/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.promotion.apply;

import com.bytechef.ee.automation.app.domain.AppInstancePromotionChanges;
import com.bytechef.ee.automation.app.promotion.plan.ChangeClass;
import com.bytechef.ee.automation.app.promotion.plan.PlannedChange;
import com.bytechef.ee.automation.promotion.dto.PromotionChange;
import com.bytechef.ee.automation.promotion.dto.PromotionChange.Kind;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record RecordedChange(
    Kind kind, String assetType, String key, @Nullable String parentName, @Nullable String name,
    @Nullable String detail, ChangeClass changeClass, @Nullable Long bindingId, @Nullable Long bindingVersion,
    Map<String, ?> applyData) {

    private static final String APPLY_DATA = "applyData";
    private static final String ASSET_TYPE = "assetType";
    private static final String BINDING_ID = "bindingId";
    private static final String BINDING_VERSION = "bindingVersion";
    private static final String CHANGE_CLASS = AppInstancePromotionChanges.CHANGE_CLASS;
    private static final String DETAIL = "detail";
    private static final String KEY = "key";
    private static final String KIND = "kind";
    private static final String NAME = "name";
    private static final String PARENT_NAME = "parentName";

    public RecordedChange {
        applyData = Map.copyOf(applyData);
    }

    public static RecordedChange of(PlannedChange plannedChange) {
        PromotionChange promotionChange = plannedChange.change();

        return new RecordedChange(
            promotionChange.kind(), promotionChange.assetType(), promotionChange.key(), promotionChange.parentName(),
            promotionChange.name(), promotionChange.detail(), plannedChange.changeClass(), plannedChange.bindingId(),
            plannedChange.bindingVersion(), plannedChange.applyData());
    }

    public static RecordedChange of(Map<?, ?> map) {
        Map<String, Object> applyData = new LinkedHashMap<>();

        if (map.get(APPLY_DATA) instanceof Map<?, ?> applyDataMap) {
            for (Map.Entry<?, ?> entry : applyDataMap.entrySet()) {
                applyData.put(String.valueOf(entry.getKey()), entry.getValue());
            }
        }

        return new RecordedChange(
            Kind.valueOf(getString(map, KIND)), getString(map, ASSET_TYPE), getString(map, KEY),
            getNullableString(map, PARENT_NAME), getNullableString(map, NAME), getNullableString(map, DETAIL),
            ChangeClass.valueOf(getString(map, CHANGE_CLASS)), getNullableLong(map, BINDING_ID),
            getNullableLong(map, BINDING_VERSION), applyData);
    }

    public static List<RecordedChange> ofAll(@Nullable Object maps) {
        if (!(maps instanceof List<?> list)) {
            return List.of();
        }

        return list.stream()
            .filter(Map.class::isInstance)
            .map(map -> of((Map<?, ?>) map))
            .toList();
    }

    public static List<Map<String, Object>> toMaps(List<RecordedChange> recordedChanges) {
        return recordedChanges.stream()
            .map(RecordedChange::toMap)
            .toList();
    }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();

        map.put(APPLY_DATA, applyData);
        map.put(ASSET_TYPE, assetType);
        map.put(BINDING_ID, bindingId);
        map.put(BINDING_VERSION, bindingVersion);
        map.put(CHANGE_CLASS, changeClass.name());
        map.put(DETAIL, detail);
        map.put(KEY, key);
        map.put(KIND, kind.name());
        map.put(NAME, name);
        map.put(PARENT_NAME, parentName);

        return map;
    }

    public RecordedChange withBinding(long writtenBindingId, long writtenBindingVersion) {
        return new RecordedChange(
            kind, assetType, key, parentName, name, detail, changeClass, writtenBindingId, writtenBindingVersion,
            applyData);
    }

    public RecordedChange withBindingVersion(long writtenBindingVersion) {
        return new RecordedChange(
            kind, assetType, key, parentName, name, detail, changeClass, bindingId, writtenBindingVersion, applyData);
    }

    private static @Nullable Long getNullableLong(Map<?, ?> map, String name) {
        return map.get(name) instanceof Number number ? number.longValue() : null;
    }

    private static @Nullable String getNullableString(Map<?, ?> map, String name) {
        Object value = map.get(name);

        return value == null ? null : String.valueOf(value);
    }

    private static String getString(Map<?, ?> map, String name) {
        return String.valueOf(Objects.requireNonNull(map.get(name), name));
    }
}
