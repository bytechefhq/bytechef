package __PACKAGE__;

import static com.bytechef.automation.project.definition.ProjectDsl.project;

import __PACKAGE__.workflow.MyWorkflow;
import com.bytechef.automation.project.ProjectHandler;
import com.bytechef.automation.project.definition.ProjectDefinition;
import com.google.auto.service.AutoService;

@AutoService(ProjectHandler.class)
public class __CLASS_NAME__ProjectHandler implements ProjectHandler {

    private static final ProjectDefinition PROJECT_DEFINITION = project("__NAME__")
        .description("A code workflow.")
        .version("__VERSION__")
        .workflows(MyWorkflow.WORKFLOW_DEFINITION);

    @Override
    public ProjectDefinition getDefinition() {
        return PROJECT_DEFINITION;
    }
}
