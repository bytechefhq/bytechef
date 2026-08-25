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

package com.bytechef.platform.configuration.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.platform.configuration.domain.Property;
import com.bytechef.platform.configuration.repository.PropertyRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * @author Ivica Cardic
 */
class PropertyServiceTest {

    private final PropertyRepository propertyRepository = mock(PropertyRepository.class);
    private final PropertyService propertyService = new PropertyServiceImpl(
        mock(PlatformTransactionManager.class), propertyRepository);

    @Test
    void testGetPropertiesByKeyPrefixFiltersByScopeIdAndEnvironment() {
        Property property = new Property();

        when(propertyRepository.findAllByKeyStartingWithAndScopeAndScopeIdAndEnvironment(
            "variable.", Property.Scope.WORKSPACE.ordinal(), 7L, 0)).thenReturn(List.of(property));

        List<Property> properties = propertyService.getPropertiesByKeyPrefix(
            "variable.", Property.Scope.WORKSPACE, 7L, 0L);

        assertThat(properties).containsExactly(property);
    }

    @Test
    void testGetPropertiesByKeyPrefixWithNullScopeIdReturnsOnlyPropertiesWithoutScopeId() {
        Property property = new Property();

        when(propertyRepository.findAllByKeyStartingWithAndScopeAndScopeIdIsNullAndEnvironment(
            "variable.", Property.Scope.EMBEDDED.ordinal(), 2)).thenReturn(List.of(property));

        List<Property> properties = propertyService.getPropertiesByKeyPrefix(
            "variable.", Property.Scope.EMBEDDED, null, 2L);

        assertThat(properties).containsExactly(property);
    }
}
