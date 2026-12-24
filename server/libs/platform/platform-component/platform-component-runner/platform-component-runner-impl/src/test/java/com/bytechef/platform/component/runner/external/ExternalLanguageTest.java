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

package com.bytechef.platform.component.runner.external;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.platform.component.runner.remote.DefaultImages;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * @author Ivica Cardic
 */
class ExternalLanguageTest {

    @Test
    void testTheTruffleAndFileNameJavaScriptIdsAreTheSameLanguage() {
        assertThat(ExternalLanguage.of("js")).isEqualTo(ExternalLanguage.JAVASCRIPT);
        assertThat(ExternalLanguage.of("javascript")).isEqualTo(ExternalLanguage.JAVASCRIPT);
    }

    @Test
    void testPythonAndShellResolve() {
        assertThat(ExternalLanguage.of("python")).isEqualTo(ExternalLanguage.PYTHON);
        assertThat(ExternalLanguage.of("shell")).isEqualTo(ExternalLanguage.SHELL);
        assertThat(ExternalLanguage.of("bash")).isEqualTo(ExternalLanguage.BASH);
    }

    @Test
    void testAnUnknownIdDoesNotResolve() {
        assertThat(ExternalLanguage.find("cobol")).isEmpty();
        assertThat(ExternalLanguage.find("R")).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(ExternalLanguage.class)
    void testEveryLanguageHasADefaultImage(ExternalLanguage externalLanguage) {
        assertThat(DefaultImages.find(externalLanguage.getLanguageId())).isPresent();
    }

    @Test
    void testZxRunsThroughNodeInItsImageAndThroughItsCommandOnAHost() {
        assertThat(ExternalLanguage.ZX.getInterpreter()).containsExactly("zx");
        assertThat(ExternalLanguage.ZX.getContainerInterpreter()).containsExactly("node", "/zx/build/cli.js");
    }

    @Test
    void testAnUnknownIdIsRejectedByName() {
        assertThatThrownBy(() -> ExternalLanguage.of("cobol"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("cobol");
    }

    @Test
    void testTheCanonicalIdIsTheSameWhicheverIdArrived() {
        ExternalLanguage fromTruffleId = ExternalLanguage.of("js");

        assertThat(fromTruffleId.getLanguageId()).isEqualTo("javascript");
    }
}
