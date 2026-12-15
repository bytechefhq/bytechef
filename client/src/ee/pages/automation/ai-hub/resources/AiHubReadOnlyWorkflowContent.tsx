import ProjectDeploymentWorkflowExecutionsSheet from '@/pages/automation/project-deployments/components/project-deployment-workflow-executions-sheet/ProjectDeploymentWorkflowExecutionsSheet';
import {WorkflowReadOnlyProvider} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {ReactNode} from 'react';

const WORKFLOW_READ_ONLY_VALUE = {useGetComponentDefinitionsQuery};

const AiHubReadOnlyWorkflowContent = ({children}: {children: ReactNode}) => (
    <WorkflowReadOnlyProvider value={WORKFLOW_READ_ONLY_VALUE}>
        <div className="flex size-full flex-col overflow-y-auto p-3">{children}</div>

        <ProjectDeploymentWorkflowExecutionsSheet />
    </WorkflowReadOnlyProvider>
);

export default AiHubReadOnlyWorkflowContent;
