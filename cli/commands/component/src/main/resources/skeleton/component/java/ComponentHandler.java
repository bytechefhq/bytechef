package __PACKAGE__;

import static com.bytechef.component.definition.ComponentDsl.component;

import __PACKAGE__.action.__CLASS_NAME__MyAction;
import com.bytechef.component.ComponentHandler;
import com.bytechef.component.definition.ComponentDefinition;
import com.google.auto.service.AutoService;

@AutoService(ComponentHandler.class)
public class __CLASS_NAME__ComponentHandler implements ComponentHandler {

    private static final ComponentDefinition COMPONENT_DEFINITION = component("__NAME__")
        .title("__TITLE__")
        .description("A custom component.")
        .icon("path:assets/__FILE_NAME__.svg")
        .version(__VERSION__)
        .actions(__CLASS_NAME__MyAction.ACTION_DEFINITION);

    @Override
    public ComponentDefinition getDefinition() {
        return COMPONENT_DEFINITION;
    }
}
