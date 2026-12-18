package __PACKAGE__.workflow;

import static com.bytechef.workflow.definition.WorkflowDsl.task;
import static com.bytechef.workflow.definition.WorkflowDsl.workflow;

import com.bytechef.workflow.definition.TaskContext;
import com.bytechef.workflow.definition.WorkflowDsl.ModifiableWorkflowDefinition;
import java.util.Map;

public final class MyWorkflow {

    public static final ModifiableWorkflowDefinition WORKFLOW_DEFINITION = workflow("myWorkflow")
        .label("My Workflow")
        .description("An example workflow.")
        .tasks(
            task("myTask")
                .label("My Task")
                .description("An example task.")
                .perform(MyWorkflow::myTask));

    private MyWorkflow() {
    }

    private static Object myTask(Map<String, ?> input, TaskContext context) {
        context.log(TaskContext.LogLevel.INFO, "myTask ran");

        return "hello";
    }
}
