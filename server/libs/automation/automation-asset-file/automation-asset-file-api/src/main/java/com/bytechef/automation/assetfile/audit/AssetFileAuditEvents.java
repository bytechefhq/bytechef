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

package com.bytechef.automation.assetfile.audit;

/**
 * @author Ivica Cardic
 */
public final class AssetFileAuditEvents {

    public static final String ASSET_FILE_CLONED = "ASSET_FILE_CLONED";
    public static final String ASSET_FILE_CONTENT_UPDATED = "ASSET_FILE_CONTENT_UPDATED";
    public static final String ASSET_FILE_CREATED = "ASSET_FILE_CREATED";
    public static final String ASSET_FILE_DELETED = "ASSET_FILE_DELETED";
    public static final String ASSET_FILE_PUBLIC_LINK_DISABLED = "ASSET_FILE_PUBLIC_LINK_DISABLED";
    public static final String ASSET_FILE_PUBLIC_LINK_ENABLED = "ASSET_FILE_PUBLIC_LINK_ENABLED";
    public static final String ASSET_FILE_RENAMED = "ASSET_FILE_RENAMED";
    public static final String ASSET_FILE_VERSION_RESTORED = "ASSET_FILE_VERSION_RESTORED";

    private AssetFileAuditEvents() {
    }
}
