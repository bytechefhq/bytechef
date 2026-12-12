import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {STAGING_ENVIRONMENT} from '@/shared/constants';
import {ProjectDeployment, ProjectDeploymentWorkflow, Workflow} from '@/shared/middleware/automation/configuration';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {render, screen, userEvent, waitFor} from '@/shared/util/test-utils';
import {ReactNode} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import ProjectDeploymentDialog from '../ProjectDeploymentDialog';

const hoisted = vi.hoisted(() => ({
    updateMutate: vi.fn(),
    workflows: [] as Workflow[],
}));

vi.mock('@/shared/queries/automation/projectWorkflows.queries', () => ({
    useGetProjectVersionWorkflowsQuery: () => ({data: hoisted.workflows, isPending: false}),
    useGetProjectWorkflowsQuery: () => ({data: hoisted.workflows}),
}));

vi.mock('@/shared/queries/automation/connections.queries', () => ({
    useGetWorkspaceConnectionsQuery: () => ({data: []}),
}));

vi.mock('@/shared/hooks/useWorkflowTestConfigurationConnections', () => ({
    default: () => ({findConnectionId: () => undefined, isFetched: true}),
}));

vi.mock('@/shared/mutations/automation/projectDeployments.mutations', () => ({
    useCreateProjectDeploymentMutation: () => ({isPending: false, mutate: vi.fn()}),
    useUpdateProjectDeploymentMutation: () => ({isPending: false, mutate: hoisted.updateMutate}),
}));

vi.mock('@/shared/hooks/useAnalytics', () => ({
    useAnalytics: () => ({captureProjectDeploymentCreated: vi.fn()}),
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: (selector: (state: {currentWorkspaceId: number}) => unknown) =>
        selector({currentWorkspaceId: 1}),
}));

vi.mock('@/pages/platform/workflow-editor/providers/workflowEditorProvider', () => ({
    WorkflowMockProvider: ({children}: {children: ReactNode}) => children,
}));

vi.mock('../ProjectDeploymentDialogBasicStep', () => ({
    default: () => null,
}));

vi.mock('../ProjectDeploymentDialogWorkflowsStep', () => ({
    default: () => null,
}));

const parentWorkflow = {
    id: 'parent-v2',
    label: 'Parent',
    tasks: [
        {
            connections: [
                {
                    componentName: 'googleMail',
                    componentVersion: 1,
                    key: 'googleMail',
                    required: true,
                    workflowNodeName: 'googleMail_1',
                },
            ],
            name: 'googleMail_1',
            type: 'googleMail/v1/getEmail',
        },
        {
            name: 'subflow_1',
            parameters: {workflowUuid: 'subflow-uuid'},
            type: 'subflow/v1/call',
        },
    ],
    triggers: [],
    workflowUuid: 'parent-uuid',
} as Workflow;

const subflowWorkflow = {
    id: 'subflow-v2',
    label: 'Subflow',
    tasks: [
        {
            connections: [
                {
                    componentName: 'googleMail',
                    componentVersion: 1,
                    key: 'googleMail',
                    required: true,
                    workflowNodeName: 'googleMail_2',
                },
            ],
            name: 'googleMail_2',
            type: 'googleMail/v1/sendEmail',
        },
    ],
    triggers: [],
    workflowUuid: 'subflow-uuid',
} as Workflow;

const renderChangeProjectVersion = async (subflowConnections: ProjectDeploymentWorkflow['connections']) => {
    render(
        <MemoryRouter>
            <TooltipProvider>
                <ProjectDeploymentDialog
                    changeProjectVersion
                    projectDeployment={{
                        enabled: true,
                        id: 21,
                        name: 'Payments',
                        projectDeploymentWorkflows: [
                            {
                                connections: [
                                    {
                                        connectionId: 7,
                                        workflowConnectionKey: 'googleMail',
                                        workflowNodeName: 'googleMail_1',
                                    },
                                ],
                                enabled: true,
                                workflowId: 'parent-v1',
                                workflowUuid: 'parent-uuid',
                            },
                            {
                                connections: subflowConnections,
                                enabled: true,
                                workflowId: 'subflow-v1',
                                workflowUuid: 'subflow-uuid',
                            },
                        ],
                        projectId: 5,
                        projectVersion: 1,
                    }}
                />
            </TooltipProvider>
        </MemoryRouter>
    );

    await userEvent.click(await screen.findByRole('button', {name: 'Next'}));
};

const getSubmittedSubflowWorkflow = async () => {
    await waitFor(() => expect(hoisted.updateMutate).toHaveBeenCalledTimes(1));

    const submittedDeployment = hoisted.updateMutate.mock.calls[0][0] as ProjectDeployment;

    return submittedDeployment.projectDeploymentWorkflows?.find(
        (projectDeploymentWorkflow) => projectDeploymentWorkflow.workflowId === 'subflow-v2'
    );
};

beforeEach(() => {
    vi.clearAllMocks();

    hoisted.workflows = [parentWorkflow, subflowWorkflow];

    environmentStore.setState({currentEnvironmentId: STAGING_ENVIRONMENT});
});

describe('ProjectDeploymentDialog subflow connections', () => {
    it("keeps a subflow's stored connections when the project version changes", async () => {
        await renderChangeProjectVersion([
            {connectionId: 9, workflowConnectionKey: 'googleMail', workflowNodeName: 'googleMail_2'},
        ]);

        await userEvent.click(await screen.findByRole('button', {name: 'Save'}));

        const submittedSubflowWorkflow = await getSubmittedSubflowWorkflow();

        expect(submittedSubflowWorkflow).toEqual(
            expect.objectContaining({
                connections: [{connectionId: 9, workflowConnectionKey: 'googleMail', workflowNodeName: 'googleMail_2'}],
                enabled: true,
            })
        );
    });

    it("applies a grouped connection to the subflow's nodes too", async () => {
        await renderChangeProjectVersion([]);

        await userEvent.click(await screen.findByRole('switch', {name: 'Group Connections'}));
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        const submittedSubflowWorkflow = await getSubmittedSubflowWorkflow();

        expect(submittedSubflowWorkflow).toEqual(
            expect.objectContaining({
                connections: [{connectionId: 7, workflowConnectionKey: 'googleMail', workflowNodeName: 'googleMail_2'}],
                enabled: true,
            })
        );
    });
});
