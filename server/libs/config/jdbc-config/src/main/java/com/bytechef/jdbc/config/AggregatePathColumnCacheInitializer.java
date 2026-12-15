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

package com.bytechef.jdbc.config;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.data.mapping.PersistentPropertyPath;
import org.springframework.data.relational.core.mapping.AggregatePath;
import org.springframework.data.relational.core.mapping.RelationalMappingContext;
import org.springframework.data.relational.core.mapping.RelationalPersistentEntity;
import org.springframework.data.relational.core.mapping.RelationalPersistentProperty;
import org.springframework.data.relational.core.sql.Table;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
class AggregatePathColumnCacheInitializer implements SmartInitializingSingleton {

    private static final int PASS_COUNT = 2;

    private final ObjectProvider<RelationalMappingContext> mappingContextProvider;

    AggregatePathColumnCacheInitializer(ObjectProvider<RelationalMappingContext> mappingContextProvider) {
        this.mappingContextProvider = mappingContextProvider;
    }

    @Override
    public void afterSingletonsInstantiated() {
        for (RelationalMappingContext mappingContext : mappingContextProvider) {
            for (int pass = 0; pass < PASS_COUNT; pass++) {
                initializeColumnCaches(mappingContext);
            }
        }
    }

    private static void initializeColumnCaches(RelationalMappingContext mappingContext) {
        for (RelationalPersistentEntity<?> persistentEntity : mappingContext.getPersistentEntities()) {
            AggregatePath.TableInfo rootTableInfo = getTableInfo(mappingContext.getAggregatePath(persistentEntity));

            cacheIdColumns(rootTableInfo, Table.create(persistentEntity.getTableName()));
            cacheIdColumns(rootTableInfo, Table.create(rootTableInfo.qualifiedTableName()));

            for (PersistentPropertyPath<RelationalPersistentProperty> propertyPath : mappingContext
                .findPersistentPropertyPaths(persistentEntity.getType(), property -> true)) {

                AggregatePath aggregatePath = mappingContext.getAggregatePath(propertyPath);

                if (aggregatePath.isEntity() && !aggregatePath.isEmbedded()) {
                    initializeColumnCaches(aggregatePath);
                }
            }
        }
    }

    private static void initializeColumnCaches(AggregatePath aggregatePath) {
        AggregatePath.TableInfo tableInfo = getTableInfo(aggregatePath);
        AggregatePath.TableInfo parentTableInfo = getTableInfo(aggregatePath.getParentPath());

        Table table = Table.create(tableInfo.qualifiedTableName());

        AggregatePath.ColumnInfos backReferenceColumnInfos = tableInfo.backReferenceColumnInfos();

        backReferenceColumnInfos.toColumnList(table);

        cacheIdColumns(tableInfo, table);
        cacheIdColumns(getTableInfo(aggregatePath.getIdDefiningParentPath()), table);
        cacheIdColumns(parentTableInfo, Table.create(parentTableInfo.qualifiedTableName()));
    }

    private static void cacheIdColumns(AggregatePath.TableInfo tableInfo, Table table) {
        AggregatePath.ColumnInfos idColumnInfos = tableInfo.idColumnInfos();

        idColumnInfos.toColumnList(table);
    }

    private static AggregatePath.TableInfo getTableInfo(AggregatePath aggregatePath) {
        return aggregatePath.getTableInfo();
    }
}
