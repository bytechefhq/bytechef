package __PACKAGE__.action;

import static com.bytechef.component.definition.ComponentDsl.action;
import static com.bytechef.component.definition.ComponentDsl.outputSchema;
import static com.bytechef.component.definition.ComponentDsl.string;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.Parameters;

public final class __CLASS_NAME__MyAction {

    public static final ModifiableActionDefinition ACTION_DEFINITION = action("myAction")
        .title("My Action")
        .description("An example action.")
        .properties(
            string("input")
                .label("Input"))
        .output(outputSchema(string()))
        .perform(__CLASS_NAME__MyAction::perform);

    private __CLASS_NAME__MyAction() {
    }

    public static String perform(
        Parameters inputParameters, Parameters connectionParameters, ActionContext actionContext) {

        return inputParameters.getString("input");
    }
}
