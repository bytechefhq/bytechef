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

/**
 * @author Ivica Cardic
 */
public final class DataTableFileSizes {

    private static final long BYTES_PER_MEGABYTE = 1024 * 1024;

    private DataTableFileSizes() {
    }

    public static String getTooLargeMessage(long maxSizeBytes) {
        return "The file is larger than " + format(maxSizeBytes);
    }

    private static String format(long sizeBytes) {
        if (sizeBytes > 0 && sizeBytes % BYTES_PER_MEGABYTE == 0) {
            return sizeBytes / BYTES_PER_MEGABYTE + " MB";
        }

        return sizeBytes + " bytes";
    }
}
