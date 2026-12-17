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

package com.bytechef.ai.copilot.repository.converter;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.postgresql.util.PGobject;
import org.springframework.data.convert.CustomConversions.StoreConversions;
import org.springframework.data.jdbc.core.convert.JdbcCustomConversions;
import org.springframework.data.jdbc.core.dialect.JdbcDialect;
import org.springframework.data.jdbc.core.mapping.JdbcSimpleTypes;
import org.springframework.data.mapping.model.SimpleTypeHolder;

/**
 * Builds {@link JdbcCustomConversions} that know {@link PGobject} as a store-supported type, so the PGobject converters
 * register without Spring Data warning that their target is not a store type.
 *
 * @author Ivica Cardic
 */
public final class PGobjectJdbcCustomConversions {

    private PGobjectJdbcCustomConversions() {
    }

    public static JdbcCustomConversions create(JdbcDialect jdbcDialect, List<?> userConverters) {
        SimpleTypeHolder dialectSimpleTypeHolder = new SimpleTypeHolder(
            jdbcDialect.simpleTypes(), JdbcSimpleTypes.HOLDER);

        SimpleTypeHolder simpleTypeHolder = new SimpleTypeHolder(Set.of(PGobject.class), dialectSimpleTypeHolder);

        List<Object> storeConverters = new ArrayList<>(jdbcDialect.getConverters());

        storeConverters.addAll(JdbcCustomConversions.storeConverters());

        return new JdbcCustomConversions(StoreConversions.of(simpleTypeHolder, storeConverters), userConverters);
    }
}
