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

package com.bytechef.platform.workflow.execution.web.rest.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.platform.workflow.execution.web.rest.model.ApprovalFormModel;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ApprovalFormMapperTest {

    private final ApprovalFormMapper approvalFormMapper = new ApprovalFormMapperImpl();

    @Test
    void testRespondentsRestrictedReachesTheForm() {
        for (boolean respondentsRestricted : new boolean[] {
            true, false
        }) {
            ApprovalFormModel approvalFormModel = approvalFormMapper.convert(
                Map.of("formTitle", "Which region?", "respondentsRestricted", respondentsRestricted));

            assertThat(approvalFormModel.getFormTitle()).isEqualTo("Which region?");
            assertThat(approvalFormModel.getRespondentsRestricted()).isEqualTo(respondentsRestricted);
        }
    }

    @Test
    void testFormWithoutRespondentsRestrictedLeavesItOut() {
        ApprovalFormModel approvalFormModel = approvalFormMapper.convert(Map.of("formTitle", "Which region?"));

        assertThat(approvalFormModel.getRespondentsRestricted()).isNull();
    }
}
