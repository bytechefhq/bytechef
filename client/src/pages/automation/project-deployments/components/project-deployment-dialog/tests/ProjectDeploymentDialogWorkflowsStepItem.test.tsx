import {Form} from '@/components/ui/form';
import {ProjectDeployment, Workflow} from '@/shared/middleware/automation/configuration';
import {render, screen} from '@/shared/util/test-utils';
import {useForm} from 'react-hook-form';
import {describe, expect, it, vi} from 'vitest';

import ProjectDeploymentDialogWorkflowsStepItem from '../ProjectDeploymentDialogWorkflowsStepItem';

vi.mock('@/shared/queries/platform/componentDefinitions.queries', () => ({
    useGetComponentDefinitionQuery: () => ({data: {name: 'httpClient', title: 'HTTP Client'}}),
}));

vi.mock('@/shared/components/InputConfigurationList', () => ({
    default: () => null,
}));

const httpClientConnection = {
    componentName: 'httpClient',
    componentVersion: 1,
    key: 'httpClient',
    required: false,
    workflowNodeName: 'httpClient_1',
};

const parentWorkflow = {
    id: 'parent',
    label: 'Parent',
    tasks: [
        {connections: [httpClientConnection], label: 'Post to INKA', name: 'httpClient_1', type: 'httpClient/v1/post'},
        {name: 'subflow_1', parameters: {workflowUuid: 'subflow-uuid'}, type: 'subflow/v1/call'},
    ],
    triggers: [],
    workflowUuid: 'parent-uuid',
} as Workflow;

const subflowWorkflow = {
    id: 'subflow',
    label: 'Subflow',
    tasks: [{connections: [httpClientConnection], label: 'Call echo', name: 'httpClient_1', type: 'httpClient/v1/get'}],
    triggers: [],
    workflowUuid: 'subflow-uuid',
} as Workflow;

const WorkflowsStepItemWithForm = () => {
    const form = useForm<ProjectDeployment>({
        defaultValues: {projectDeploymentWorkflows: [{connections: [{}, {}], workflowId: 'parent'}]},
    });

    return (
        <Form {...form}>
            <ProjectDeploymentDialogWorkflowsStepItem
                control={form.control}
                formState={form.formState}
                label="Parent"
                setValue={form.setValue}
                workflow={parentWorkflow}
                workflowIndex={0}
                workflows={[parentWorkflow, subflowWorkflow]}
            />
        </Form>
    );
};

describe('ProjectDeploymentDialogWorkflowsStepItem', () => {
    it("labels a subflow's connection with the subflow's own step label", () => {
        render(<WorkflowsStepItemWithForm />);

        expect(screen.getByText('Post to INKA')).toBeInTheDocument();
        expect(screen.getByText('Call echo')).toBeInTheDocument();
    });
});
