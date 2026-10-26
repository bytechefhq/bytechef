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

package com.bytechef.platform.component.domain;

import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.component.definition.Authorization.ProtectedResourceUrlFunction;
import com.fasterxml.jackson.annotation.JsonCreator;
import edu.umd.cs.findbugs.annotations.Nullable;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.apache.commons.lang3.StringUtils;

/**
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
public final class Authorization {

    private String description;
    private boolean discovery;
    private List<String> detectOn;
    private String name;
    private List<? extends Property> properties;
    private List<Object> refreshOn;
    private String title;
    private AuthorizationType type;

    @JsonCreator
    private Authorization() {
    }

    public Authorization(com.bytechef.component.definition.Authorization authorization) {
        this.description = authorization.getDescription()
            .orElse(null);
        this.detectOn = authorization.getDetectOn();
        this.properties = CollectionUtils.map(
            authorization.getProperties(),
            valueProperty -> (ValueProperty<?>) Property.toProperty(valueProperty));

        this.type = Objects.requireNonNull(authorization.getType(), "type is required");

        this.name = StringUtils.lowerCase(type.name());

        this.title = authorization.getTitle()
            .orElse(name);

        this.refreshOn = authorization.getRefreshOn();

        Optional<ProtectedResourceUrlFunction> protectedResourceUrlFunctionOptional =
            authorization.getProtectedResourceUrl();

        this.discovery = protectedResourceUrlFunctionOptional.isPresent();
    }

    @Nullable
    public String getDescription() {
        return description;
    }

    public boolean isDiscovery() {
        return discovery;
    }

    public String getName() {
        return name;
    }

    public List<? extends Property> getProperties() {
        return properties;
    }

    public String getTitle() {
        return title;
    }

    public AuthorizationType getType() {
        return type;
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }

        if (!(object instanceof Authorization that)) {
            return false;
        }

        return Objects.equals(description, that.description) && discovery == that.discovery &&
            Objects.equals(detectOn, that.detectOn) &&
            Objects.equals(name, that.name) && Objects.equals(properties, that.properties) &&
            Objects.equals(refreshOn, that.refreshOn) && Objects.equals(title, that.title) && type == that.type;
    }

    @Override
    public int hashCode() {
        return Objects.hash(description, discovery, name, properties, title, type);
    }

    public List<String> getDetectOn() {
        return detectOn;
    }

    public List<Object> getRefreshOn() {
        return refreshOn;
    }

    @Override
    public String toString() {
        return "Authorization{" +
            "name='" + name + '\'' +
            ", type=" + type +
            ", title='" + title + '\'' +
            ", description='" + description + '\'' +
            ", properties=" + properties +
            ", refreshOn=" + refreshOn +
            ", detectOn=" + detectOn +
            ", discovery=" + discovery +
            '}';
    }
}
