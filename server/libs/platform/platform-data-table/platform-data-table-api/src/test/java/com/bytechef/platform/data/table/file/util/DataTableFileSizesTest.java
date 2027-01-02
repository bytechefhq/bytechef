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

package com.bytechef.platform.data.table.file.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * @author Ivica Cardic
 */
class DataTableFileSizesTest {

    @ParameterizedTest
    @CsvSource({
        "0, The file is larger than 0 bytes", "5, The file is larger than 5 bytes",
        "1048575, The file is larger than 1048575 bytes", "1048576, The file is larger than 1 MB",
        "1048577, The file is larger than 1048577 bytes", "10485760, The file is larger than 10 MB"
    })
    void testTextOfAFileThatIsTooLarge(long maxSizeBytes, String text) {
        assertThat(DataTableFileSizes.getTooLargeMessage(maxSizeBytes)).isEqualTo(text);
    }
}
