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

package com.bytechef.component.whatsapp.action;

import static com.bytechef.component.definition.ComponentDsl.action;
import static com.bytechef.component.definition.ComponentDsl.array;
import static com.bytechef.component.definition.ComponentDsl.object;
import static com.bytechef.component.definition.ComponentDsl.outputSchema;
import static com.bytechef.component.definition.ComponentDsl.string;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.whatsapp.util.WhatsAppTemplateUtils;
import com.bytechef.component.whatsapp.util.WhatsAppTemplateUtils.Template;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * @author Ivica Cardic
 */
public class WhatsAppListTemplatesAction {

    public static final ModifiableActionDefinition ACTION_DEFINITION = action("listTemplates")
        .title("List Templates")
        .description(
            "Lists the approved message templates of the WhatsApp Business Account. The connection needs the WhatsApp "
                +
                "Business Account ID.")
        .output(
            outputSchema(
                array()
                    .items(
                        object()
                            .properties(
                                string("name")
                                    .description("Name of the template."),
                                string("language")
                                    .description("Language code of the template."),
                                string("category")
                                    .description("Category of the template."),
                                string("body")
                                    .description("Text of the template's body."),
                                array("variables")
                                    .description("Variables of the body, in the order they appear.")
                                    .items(string())))))
        .help("", "https://docs.bytechef.io/reference/components/whatsapp_v1#list-templates")
        .perform(WhatsAppListTemplatesAction::perform);

    private WhatsAppListTemplatesAction() {
    }

    public static Object perform(
        Parameters inputParameters, Parameters connectionParameters, ActionContext actionContext) {

        List<Map<String, Object>> templates = new ArrayList<>();

        for (Template template : WhatsAppTemplateUtils.getTemplates(null, connectionParameters, actionContext)) {
            templates.add(
                Map.of(
                    "name", template.name(), "language", template.language(), "category", template.category(), "body",
                    template.body(), "variables", template.variables()));
        }

        return templates;
    }
}
