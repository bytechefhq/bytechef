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

package com.bytechef.atlas.execution.service;

import com.bytechef.atlas.execution.domain.Context;
import com.bytechef.file.storage.domain.FileEntry;
import java.util.List;
import java.util.Optional;

/**
 * @author Ivica Cardic
 */
public interface ContextService {

    void deleteStackContexts(long stackId, Context.Classname classname);

    /**
     * Returns the first context pushed for the stack without a sub stack, i.e. the one an execution started with.
     */
    Optional<FileEntry> fetchFirst(long stackId, Context.Classname classname);

    List<FileEntry> getStackFileEntries(long stackId, Context.Classname classname);

    FileEntry peek(long stackId, Context.Classname classname);

    FileEntry peek(long stackId, int subStackId, Context.Classname classname);

    void push(long stackId, Context.Classname classname, FileEntry value);

    void push(long stackId, int subStackId, Context.Classname classname, FileEntry value);
}
