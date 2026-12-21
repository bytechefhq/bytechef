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

package com.bytechef.platform.workflow.test.dto;

/**
 * Where the trigger output of a test run came from.
 *
 * @author Ivica Cardic
 */
public enum TriggerDataSource {

    /**
     * The inputs of the test run carried the trigger output under the trigger's name.
     */
    INPUTS,

    /**
     * The trigger's saved sample output was used.
     */
    SAMPLE_OUTPUT,

    /**
     * The test run had no trigger output, because the workflow has no trigger or nothing supplied one.
     */
    NONE
}
