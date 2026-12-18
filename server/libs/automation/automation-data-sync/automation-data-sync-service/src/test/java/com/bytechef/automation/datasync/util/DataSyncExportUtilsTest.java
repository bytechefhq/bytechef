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

package com.bytechef.automation.datasync.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.automation.datasync.domain.DataSync.TriggerType;
import com.bytechef.automation.datasync.domain.DataSyncElement.Kind;
import com.bytechef.automation.datasync.util.DataSyncExportUtils.ExportedDataSync;
import com.bytechef.automation.datasync.util.DataSyncExportUtils.ExportedElement;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class DataSyncExportUtilsTest {

    private static final String SOURCE =
        "{'kind':'SOURCE','componentName':'csvFile','componentVersion':1,'operationName':'read'}";

    @Test
    void testReadTreatsMissingParametersAsEmpty() {
        ExportedDataSync exportedDataSync = DataSyncExportUtils.read(
            json("{'exportVersion':1,'title':'Orders','triggerType':'MANUAL','elements':[" + SOURCE + "]}"));

        assertThat(exportedDataSync.description()).isNull();
        assertThat(exportedDataSync.triggerType()).isEqualTo(TriggerType.MANUAL);
        assertThat(exportedDataSync.triggerParameters()).isEmpty();
        assertThat(exportedDataSync.elements())
            .containsExactly(new ExportedElement(Kind.SOURCE, "csvFile", 1, "read", Map.of()));
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|', quoteCharacter = '"',
        textBlock = """
            not json                                                                  | is not valid JSON
            null                                                                      | is empty
            {'exportVersion':2}                                                       | unsupported exportVersion 2
            {'exportVersion':1,'title':' '}                                           | carries no title
            {'exportVersion':1,'title':'A','triggerType':'HOURLY','elements':[]}      | unknown triggerType 'HOURLY'
            {'exportVersion':1,'title':'A','triggerType':'MANUAL'}                    | carries no elements list
            {'exportVersion':1,'title':'A','description':{},'triggerType':'MANUAL','elements':[]} | a description that is not a string
            {'exportVersion':1,'title':'A','triggerType':'MANUAL','triggerParameters':[],'elements':[]} | a triggerParameters that is not an object
            """)
    void testReadRejectsMalformedDataSync(String document, String message) {
        assertThatThrownBy(() -> DataSyncExportUtils.read(json(document)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining(message);
    }

    @Test
    void testReadRejectsMalformedElements() {
        assertElementsRejected("'source'", "entry that is not an object");
        assertElementsRejected(SOURCE + "," + SOURCE, "more than one SOURCE");
        assertElementsRejected(SOURCE.replace("SOURCE", "FILTER"), "unknown kind 'FILTER'");
        assertElementsRejected(SOURCE.replace("'read'", "' '"), "without kind, componentName");
        assertElementsRejected(
            SOURCE.replace("}", ",'parameters':'x'}"), "a parameters that is not an object");
    }

    private static void assertElementsRejected(String elements, String message) {
        String document = "{'exportVersion':1,'title':'A','triggerType':'MANUAL','elements':[" + elements + "]}";

        assertThatThrownBy(() -> DataSyncExportUtils.read(json(document)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining(message);
    }

    private static String json(String document) {
        return document.replace('\'', '"');
    }
}
