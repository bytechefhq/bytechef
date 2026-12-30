/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.scim.filter;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.platform.user.scim.filter.ScimFilterParser.Attribute;
import com.bytechef.ee.platform.user.scim.filter.ScimFilterParser.Condition;
import com.bytechef.ee.platform.user.scim.filter.ScimFilterParser.ScimFilter;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @version ee
 */
class ScimFilterParserTest {

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
        "   ", "\t"
    })
    void testParseReturnsNullForNullOrBlankExpression(String filterExpression) {
        assertThat(ScimFilterParser.parse(filterExpression)).isNull();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
        "userName eq \"john.doe@example.com\" | USER_NAME | john.doe@example.com",
        "USERNAME EQ \"John.Doe@Example.com\" | USER_NAME | John.Doe@Example.com",
        "externalId eq \"abc and 123\" | EXTERNAL_ID | abc and 123",
        "emails[type eq \"work\"].value eq \"john@example.com\" | EMAIL | john@example.com",
        "Emails[Type Eq \"Work\"].Value Eq \"john@example.com\" | EMAIL | john@example.com",
        "`   userName    eq    \"john\"   ` | USER_NAME | john",
        "userName eq \"\" | USER_NAME | ``"
    })
    void testParseACondition(String filterExpression, Attribute attribute, String value) {
        assertThat(ScimFilterParser.parse(filterExpression))
            .isEqualTo(new ScimFilter(List.of(new Condition(attribute, value))));
    }

    @Test
    void testParseConditionsJoinedByAnd() {
        ScimFilter scimFilter = ScimFilterParser.parse(
            "userName eq \"john\" and externalId eq \"1\" AND emails[type eq \"work\"].value eq \"john@example.com\"");

        assertThat(scimFilter).isEqualTo(
            new ScimFilter(
                List.of(
                    new Condition(Attribute.USER_NAME, "john"), new Condition(Attribute.EXTERNAL_ID, "1"),
                    new Condition(Attribute.EMAIL, "john@example.com"))));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {
        "",
        "userName co \"john\"",
        "userName sw \"john\"",
        "userName pr",
        "userName eq john",
        "userName eq \"john\" and active eq \"true\"",
        "userName eq \"john\" or externalId eq \"1\"",
        "userName eq \"john\" and",
        "userName eq \"john\"and externalId eq \"1\"",
        "not (userName eq \"john\")",
        "(userName eq \"john\")",
        "displayName eq \"John\"",
        "emails.value eq \"john@example.com\"",
        "emails[type eq \"home\"].value eq \"john@example.com\"",
        "eq \"john\"",
        "userName eq \"jo\"hn\""
    })
    void testParseReturnsNullForUnsupportedExpressions(String filterExpression) {
        assertThat(ScimFilterParser.parse(filterExpression)).isNull();
    }
}
