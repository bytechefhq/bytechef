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

package com.bytechef.component.file.storage.action;

import static com.bytechef.component.definition.ComponentDsl.action;
import static com.bytechef.component.definition.ComponentDsl.fileEntry;
import static com.bytechef.component.definition.ComponentDsl.outputSchema;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.file.storage.constant.FileStorageConstants.FILENAME;
import static com.bytechef.component.file.storage.constant.FileStorageConstants.URL;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.FileEntry;
import com.bytechef.component.definition.Parameters;

/**
 * File storage download action for workflow automation. Downloads files from URLs.
 *
 * @author Ivica Cardic
 */
public class FileStorageDownloadAction {

    public static final ModifiableActionDefinition ACTION_DEFINITION = action("download")
        .title("Download File")
        .description("Download a file from the URL.")
        .properties(
            string(URL)
                .label("URL")
                .description("The URL to download a file from.")
                .required(true),
            string(FILENAME)
                .label("Filename")
                .description("Filename to set for data. By default, \"file.txt\" will be used.")
                .defaultValue("file.txt"))
        .output(outputSchema(fileEntry().description("Downloaded file.")))
        .help("", "https://docs.bytechef.io/reference/components/file-storage_v1#download-file")
        .perform(FileStorageDownloadAction::perform);

    protected static FileEntry perform(
        Parameters inputParameters, Parameters connectionParameters, ActionContext context) {

        Http.Response response = context.http(http -> http.get(inputParameters.getRequiredString(URL)))
            .header("Accept-Encoding", "identity")
            .configuration(
                Http.responseType(Http.ResponseType.BINARY)
                    .filename(inputParameters.getRequiredString(FILENAME))
                    .followRedirect(true)
                    .progressListener(
                        progress -> context.event(event -> event.publishActionProgressEvent(progress))))
            .execute();

        int statusCode = response.getStatusCode();

        if (statusCode < 200 || statusCode > 299) {
            throw new IllegalStateException("Server returned responseCode=%s".formatted(statusCode));
        }

        return response.getBody(FileEntry.class);
    }
}
