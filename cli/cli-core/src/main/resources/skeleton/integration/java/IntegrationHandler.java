package __PACKAGE__;

import static com.bytechef.embedded.integration.definition.IntegrationDsl.integration;

import __PACKAGE__.workflow.MyWorkflow;
import com.bytechef.embedded.integration.IntegrationHandler;
import com.bytechef.embedded.integration.definition.IntegrationDefinition;
import com.google.auto.service.AutoService;

@AutoService(IntegrationHandler.class)
public class __CLASS_NAME__IntegrationHandler implements IntegrationHandler {

    private static final IntegrationDefinition INTEGRATION_DEFINITION = integration("__NAME__", __VERSION__)
        .name("__DISPLAY_NAME__")
        .description("A code workflow integration.")
        .version("0.0.1")
        .workflows(MyWorkflow.WORKFLOW_DEFINITION);

    @Override
    public IntegrationDefinition getDefinition() {
        return INTEGRATION_DEFINITION;
    }
}
