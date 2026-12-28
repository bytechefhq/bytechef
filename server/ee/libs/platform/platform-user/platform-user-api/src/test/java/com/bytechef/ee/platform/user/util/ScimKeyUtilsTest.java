/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ScimKeyUtilsTest {

    private static final String RANDOM = "_aB3-_aB3-_aB3-_aB3-_aB3-_aB3-_aB3-_aB3-_aB";

    @ParameterizedTest
    @ValueSource(strings = {
        "public", "000001"
    })
    void testCreateKeyCarriesTheTenant(String tenantId) {
        String scimKey = ScimKeyUtils.createKey(tenantId);

        assertThat(scimKey).matches("scim_" + tenantId + "_[A-Za-z0-9_-]{43}");
        assertThat(ScimKeyUtils.fetchTenantId(scimKey)).contains(tenantId);
    }

    @RepeatedTest(50)
    void testCreateKeyIsReadBackForEveryRandomPart() {
        assertThat(ScimKeyUtils.fetchTenantId(ScimKeyUtils.createKey("000001"))).contains("000001");
    }

    @Test
    void testCreateKeyIsDifferentEveryTime() {
        Set<String> scimKeys = new HashSet<>();

        for (int index = 0; index < 100; index++) {
            scimKeys.add(ScimKeyUtils.createKey("public"));
        }

        assertThat(scimKeys).hasSize(100);
    }

    @Test
    void testFetchTenantIdWithSeparatorsInTheRandomPart() {
        assertThat(RANDOM).hasSize(43);
        assertThat(ScimKeyUtils.fetchTenantId("scim_000001_" + RANDOM)).contains("000001");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "scim_", "scim__", "scim_000001", "scim_000001_short", "scim__" + RANDOM, "scim_" + RANDOM,
        "other_000001_" + RANDOM, "scim_000001x" + RANDOM + "x", RANDOM
    })
    void testFetchTenantIdOfAnotherValueIsEmpty(String scimKey) {
        assertThat(ScimKeyUtils.fetchTenantId(scimKey)).isEmpty();
    }

    @Test
    void testHashIsLowerCaseHexSha256() {
        assertThat(ScimKeyUtils.hash("abc"))
            .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }
}
