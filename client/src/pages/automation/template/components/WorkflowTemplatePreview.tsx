import PageLoader from '@/components/PageLoader';
import WorkflowStepsCanvas from '@/shared/components/workflow-steps/components/WorkflowStepsCanvas';
import {getWorkflowSteps} from '@/shared/components/workflow-steps/utils/workflowSteps';
import {Workflow} from '@/shared/middleware/platform/configuration';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {useGetTaskDispatcherDefinitionsQuery} from '@/shared/queries/platform/taskDispatcherDefinitions.queries';
import {useMemo} from 'react';

const WorkflowTemplatePreview = ({workflow}: {workflow: Workflow}) => {
    const {
        data: componentDefinitions,
        error: componentDefinitionsError,
        isLoading: componentDefinitionsLoading,
    } = useGetComponentDefinitionsQuery({
        actionDefinitions: true,
        clusterElementDefinitions: true,
        triggerDefinitions: true,
    });

    const {
        data: taskDispatcherDefinitions,
        error: taskDispatcherDefinitionsError,
        isLoading: taskDispatcherDefinitionsLoading,
    } = useGetTaskDispatcherDefinitionsQuery();

    const componentDefinitionsByName = useMemo(
        () => Object.fromEntries((componentDefinitions ?? []).map((definition) => [definition.name, definition])),
        [componentDefinitions]
    );

    const taskDispatcherDefinitionsByName = useMemo(
        () => Object.fromEntries((taskDispatcherDefinitions ?? []).map((definition) => [definition.name, definition])),
        [taskDispatcherDefinitions]
    );

    const workflowSteps = useMemo(
        () =>
            getWorkflowSteps(
                workflow,
                new Map(
                    [...(taskDispatcherDefinitions ?? []), ...(componentDefinitions ?? [])].map(({name, title}) => [
                        name,
                        title || name,
                    ])
                )
            ),
        [componentDefinitions, taskDispatcherDefinitions, workflow]
    );

    return (
        <div className="flex size-full flex-col">
            <PageLoader
                errors={[componentDefinitionsError, taskDispatcherDefinitionsError]}
                loading={componentDefinitionsLoading || taskDispatcherDefinitionsLoading}
            >
                {componentDefinitions && taskDispatcherDefinitions && (
                    <WorkflowStepsCanvas
                        componentDefinitionsByName={componentDefinitionsByName}
                        label={`Steps of ${workflow.label || 'the workflow'}`}
                        taskDispatcherDefinitionsByName={taskDispatcherDefinitionsByName}
                        workflowSteps={workflowSteps}
                    />
                )}
            </PageLoader>
        </div>
    );
};

export default WorkflowTemplatePreview;
