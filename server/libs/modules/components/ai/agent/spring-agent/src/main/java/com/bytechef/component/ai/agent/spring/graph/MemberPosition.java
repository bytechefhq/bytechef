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

package com.bytechef.component.ai.agent.spring.graph;

/**
 * What the place of a member in the container means for its runs.
 *
 * @param last        whether the answer of the member is always the answer of the whole run, so it can be streamed
 * @param suspendable whether the member may pause the run
 * @author Ivica Cardic
 */
public record MemberPosition(boolean last, boolean suspendable) {

    MemberPosition withLast(boolean last) {
        return new MemberPosition(this.last && last, suspendable);
    }
}
