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
        "userName eq \"\" | USER_NAME | ``",
        "externalId eq \"DOMAIN\\\\User \\\"A\\\"\" | EXTERNAL_ID | `DOMAIN\\User \"A\"`"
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

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', nullValues = "NULL", value = {
        "displayName eq \"Finance and Legal\" | Finance and Legal | NULL",
        "DISPLAYNAME EQ \"Finance\" | Finance | NULL",
        "externalId eq \"abc\" | NULL | abc",
        "displayName eq \"Finance\" and externalId eq \"abc\" | Finance | abc",
        "externalId eq \"abc\" AND displayName eq \"Finance\" | Finance | abc",
        "displayName eq \"DOMAIN\\Finance\" | `DOMAIN\\Finance` | NULL",
        "displayName eq \"DOMAIN\\\\Finance\" | `DOMAIN\\Finance` | NULL",
        "displayName eq \"The \\\"A\\\" team\" | `The \"A\" team` | NULL"
    })
    void testParseAGroupFilter(String filterExpression, String displayName, String externalId) {
        assertThat(ScimFilterParser.parseGroupFilter(filterExpression))
            .isEqualTo(new ScimGroupFilter(displayName, externalId));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {
        "", "displayName", "displayName co \"Fin\"", "displayName eq Finance", "displayName eq \"Finance",
        "displayName eq \"Fin\"ance\"", "userName eq \"john\"", "members eq \"1\"",
        "displayName eq \"Finance\" and displayName eq \"Legal\"", "displayName eq \"Finance\" or externalId eq \"1\"",
        "externalId eq \"1\" and externalId eq \"2\"", "displayName eq \"Finance\" and"
    })
    void testParseGroupFilterReturnsNullForUnsupportedExpressions(String filterExpression) {
        assertThat(ScimFilterParser.parseGroupFilter(filterExpression)).isNull();
    }
}
