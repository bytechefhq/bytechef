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
import com.bytechef.component.definition.Property;
import com.fasterxml.jackson.annotation.JsonCreator;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public class NumberProperty extends ValueProperty<Double> implements OptionsDataSourceAware {

    private Integer maxNumberPrecision;
    private Double maxValue;
    private Integer minNumberPrecision;
    private Double minValue;
    private Integer numberPrecision;
    private List<Option> options;
    private OptionsDataSource optionsDataSource;

    @JsonCreator
    private NumberProperty() {
    }

    public NumberProperty(Property.NumberProperty numberProperty) {
        super(numberProperty);

        this.maxNumberPrecision = numberProperty.getMaxNumberPrecision()
            .orElse(null);
        this.maxValue = numberProperty.getMaxValue()
            .orElse(null);
        this.minNumberPrecision = numberProperty.getMinNumberPrecision()
            .orElse(null);
        this.minValue = numberProperty.getMinValue()
            .orElse(null);
        this.numberPrecision = numberProperty.getNumberPrecision()
            .orElse(null);
        this.options = CollectionUtils.map(numberProperty.getOptions(), Option::new);
        this.optionsDataSource = numberProperty.getOptionsDataSource()
            .map(OptionsDataSource::new)
            .orElse(null);
    }

    @Override
    public Object accept(PropertyVisitor propertyVisitor) {
        return propertyVisitor.visit(this);
    }

    public Integer getMaxNumberPrecision() {
        return maxNumberPrecision;
    }

    @Nullable
    public Double getMaxValue() {
        return maxValue;
    }

    @Nullable
    public Integer getMinNumberPrecision() {
        return minNumberPrecision;
    }

    @Nullable
    public Double getMinValue() {
        return minValue;
    }

    @Nullable
    public Integer getNumberPrecision() {
        return numberPrecision;
    }

    public List<Option> getOptions() {
        return Collections.unmodifiableList(options);
    }

    @Nullable
    public OptionsDataSource getOptionsDataSource() {
        return optionsDataSource;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o)
            return true;
        if (!(o instanceof NumberProperty that))
            return false;
        return Objects.equals(maxValue, that.maxValue) && Objects.equals(minValue, that.minValue)
            && Objects.equals(numberPrecision, that.numberPrecision) && Objects.equals(options, that.options)
            && Objects.equals(optionsDataSource, that.optionsDataSource);
    }

    @Override
    public int hashCode() {
        return Objects.hash(maxValue, minValue, numberPrecision, options, optionsDataSource);
    }

    @Override
    public String toString() {
        return "NumberProperty{" +
            "name='" + name + '\'' +
            ", type=" + type +
            ", controlType=" + controlType +
            ", required=" + required +
            ", hidden=" + hidden +
            ", expressionEnabled=" + expressionEnabled +
            ", displayCondition='" + displayCondition + '\'' +
            ", description='" + description + '\'' +
            ", advancedOption=" + advancedOption +
            ", exampleValue=" + exampleValue +
            ", defaultValue=" + defaultValue +
            ", optionsDataSource=" + optionsDataSource +
            ", options=" + options +
            ", numberPrecision=" + numberPrecision +
            ", minValue=" + minValue +
            ", minNumberPrecision=" + minNumberPrecision +
            ", maxValue=" + maxValue +
            ", maxNumberPrecision=" + maxNumberPrecision +
            "} " + super.toString();
    }
}
