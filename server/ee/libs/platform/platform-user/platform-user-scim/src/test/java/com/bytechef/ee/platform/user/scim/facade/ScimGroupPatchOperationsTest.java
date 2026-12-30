/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.scim.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.platform.user.domain.ScimGroupContent;
import com.bytechef.ee.platform.user.scim.exception.ScimBadRequestException;
import com.bytechef.ee.platform.user.scim.model.ScimPatchRequest;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Arrays;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ScimGroupPatchOperationsTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final ScimGroupContent SCIM_GROUP_CONTENT = new ScimGroupContent(
        "Finance", "ext-1", Set.of("11", "12"));

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
        "{'op':'Add','path':'members','value':[{'$ref':null,'value':'13'}]} | 11,12,13",
        "{'op':'add','path':'members','value':[{'value':'12','display':'b'}]} | 11,12",
        "{'op':'add','path':'MEMBERS','value':{'value':13}} | 11,12,13",
        "{'op':'add','path':'members','value':[]} | 11,12",
        "{'op':'add','path':'members','value':[{'value':'13','type':'group'}]} | 11,12,Groups/13",
        "{'op':'add','path':'members','value':[{'value':'13','$ref':'/scim/v2/Groups/13'}]} | 11,12,Groups/13",
        "{'op':'add','path':'members','value':[{'value':'13','$ref':'/scim/v2/Users/13','type':'User'}]} | 11,12,13",
        "{'op':'remove','path':'members','value':[{'value':'12','type':'Group'}]} | 11,12",
        "{'op':'add','value':{'members':[{'value':'13'}]}} | 11,12,13",
        "{'op':'Remove','path':'members','value':[{'$ref':null,'value':'12'}]} | 11",
        "{'op':'remove','path':'members','value':[{'value':'99'}]} | 11,12",
        "{'op':'remove','path':'members','value':[]} | 11,12",
        "{'op':'remove','path':'members[value eq \\'12\\']'} | 11",
        "{'op':'Remove','path':'Members[ Value EQ \\'12\\' ]'} | 11",
        "{'op':'remove','path':'members[value eq \\'99\\']'} | 11,12",
        "{'op':'remove','path':'urn:ietf:params:scim:schemas:core:2.0:Group:members[value eq \\'11\\']'} | 12",
        "{'op':'remove','path':'members'} | ``",
        "{'op':'remove','path':'members','value':null} | ``",
        "{'op':'replace','path':'members','value':[{'value':'13'}]} | 13",
        "{'op':'replace','path':'members','value':[]} | ``",
        "{'op':'replace','path':'members','value':null} | ``",
        "{'op':'replace','value':{'members':[{'value':'13'}]}} | 13",
        "`{'op':'remove','path':'members[value eq \\'11\\']'},{'op':'add','path':'members','value':[{'value':'13'}]}` | 12,13",
        "`{'op':'replace','path':'members','value':[{'value':'13'}]},{'op':'add','path':'members','value':[{'value':'14'}]}` | 13,14"
    })
    void testMemberOperations(String operations, String memberIds) throws Exception {
        ScimGroupContent scimGroupContent = patch(operations);

        Set<String> expectedMemberIds = Arrays.stream(memberIds.split(","))
            .filter(memberId -> !memberId.isEmpty())
            .collect(Collectors.toSet());

        assertThat(scimGroupContent).isEqualTo(new ScimGroupContent("Finance", "ext-1", expectedMemberIds));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "NULL", value = {
        "{'op':'Replace','path':'displayName','value':'New'} | New | ext-1",
        "{'op':'add','path':'urn:ietf:params:scim:schemas:core:2.0:Group:displayName','value':'New'} | New | ext-1",
        "{'op':'replace','value':{'id':'5','displayName':'New'}} | New | ext-1",
        "{'op':'replace','value':{'schemas':[],'meta':{},'displayName':'New','externalId':'abc'}} | New | abc",
        "{'op':'add','path':'externalId','value':'abc'} | Finance | abc",
        "{'op':'replace','path':'externalId','value':null} | Finance | NULL",
        "{'op':'remove','path':'externalId'} | Finance | NULL"
    })
    void testAttributeOperations(String operations, String displayName, String externalId) throws Exception {
        assertThat(patch(operations)).isEqualTo(new ScimGroupContent(displayName, externalId, Set.of("11", "12")));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
        "{'op':'replace','path':'description','value':'x'} | invalidPath",
        "{'op':'replace','path':'id','value':'5'} | invalidPath",
        "{'op':'replace','value':{'description':'x'}} | invalidPath",
        "{'op':'remove','path':'description'} | invalidPath",
        "{'op':'remove','path':'members[display eq \\'Anna\\']'} | invalidPath",
        "{'op':'remove','path':'members[value co \\'1\\']'} | invalidPath",
        "{'op':'replace','path':'members[value eq \\'11\\']','value':{'value':'13'}} | invalidPath",
        "{'op':'move','path':'members'} | invalidSyntax",
        "{'path':'members'} | invalidSyntax",
        "null | invalidSyntax",
        "{'op':'replace','value':'x'} | invalidSyntax",
        "{'op':'remove'} | noTarget",
        "{'op':'remove','path':'displayName'} | mutability",
        "{'op':'replace','path':'displayName','value':' '} | invalidValue",
        "{'op':'replace','path':'displayName','value':null} | invalidValue",
        "{'op':'replace','path':'displayName','value':['x']} | invalidValue",
        "{'op':'add','path':'members'} | invalidValue",
        "{'op':'add','path':'members','value':['13']} | invalidValue",
        "{'op':'add','path':'members','value':[{'display':'Anna'}]} | invalidValue",
        "{'op':'remove','path':'members','value':[{'display':'Anna'}]} | invalidValue"
    })
    void testAnUnsupportedOperationIsRefused(String operations, String scimType) {
        assertThatThrownBy(() -> patch(operations))
            .isInstanceOf(ScimBadRequestException.class)
            .extracting("scimType")
            .isEqualTo(scimType);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "displayName", "externalId"
    })
    void testATooLongValueIsRefused(String path) {
        String operation = "{'op':'replace','path':'" + path + "','value':'" + "x".repeat(256) + "'}";

        assertThatThrownBy(() -> patch(operation))
            .isInstanceOf(ScimBadRequestException.class)
            .extracting("scimType")
            .isEqualTo(ScimBadRequestException.INVALID_VALUE);
    }

    @Test
    void testARequestWithoutOperationsIsRefused() {
        for (String operations : Arrays.asList("", null)) {
            assertThatThrownBy(() -> patch(operations))
                .isInstanceOf(ScimBadRequestException.class)
                .extracting("scimType")
                .isEqualTo(ScimBadRequestException.INVALID_SYNTAX);
        }
    }

    private static ScimGroupContent patch(String operations) throws JsonProcessingException {
        String json = operations == null ? "{}" : "{'Operations':[" + operations + "]}";

        String quotedJson = json.replace("\\'", "\\\"")
            .replace('\'', '"');

        UnaryOperator<ScimGroupContent> scimGroupContentOperator = ScimGroupPatchOperations.parse(
            OBJECT_MAPPER.readValue(quotedJson, ScimPatchRequest.class));

        return scimGroupContentOperator.apply(SCIM_GROUP_CONTENT);
    }
}
