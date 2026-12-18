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
}));

vi.mock('@/shared/queries/automation/projects.queries', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/queries/automation/projects.queries')>()),
    useGetProjectQuery: () => ({data: {id: 5, lastProjectVersion: 3, name: 'Payments'}}),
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

const nestedSubflowWorkflow = {
    id: 'nested-subflow-v2',
    label: 'Nested subflow',
    tasks: [
        {
            connections: [
                {
                    componentName: 'httpClient',
                    componentVersion: 1,
                    key: 'httpClient',
                    required: true,
                    workflowNodeName: 'httpClient_1',
                },
            ],
            name: 'httpClient_1',
            type: 'httpClient/v1/get',
        },
    ],
    triggers: [],
    workflowUuid: 'nested-subflow-uuid',
} as Workflow;

const subflowCallingNestedSubflowWorkflow = {
    ...subflowWorkflow,
    tasks: [
        ...(subflowWorkflow.tasks ?? []),
        {
            name: 'subflow_2',
            parameters: {workflowUuid: 'nested-subflow-uuid'},
            type: 'subflow/v1/call',
        },
    ],
} as Workflow;

const parentWithoutOwnConnectionsWorkflow = {
    ...parentWorkflow,
    tasks: parentWorkflow.tasks?.filter((task) => task.type.startsWith('subflow')),
} as Workflow;

const subflowSharingParentNodeNameWorkflow = {
    ...subflowWorkflow,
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
            type: 'googleMail/v1/sendEmail',
        },
    ],
} as Workflow;

const subflowWithInputWorkflow = {
    ...subflowWorkflow,
    inputs: [{label: 'Amount', name: 'amount', required: true, type: 'string'}],
} as Workflow;

const parentProjectDeploymentWorkflow: ProjectDeploymentWorkflow = {
    connections: [{connectionId: 7, workflowConnectionKey: 'googleMail', workflowNodeName: 'googleMail_1'}],
    enabled: true,
    workflowId: 'parent-v1',
    workflowUuid: 'parent-uuid',
};

const renderChangeProjectVersion = async (projectDeploymentWorkflows: ProjectDeploymentWorkflow[]) => {
    render(
        <MemoryRouter>
            <TooltipProvider>
                <ProjectDeploymentDialog
                    changeProjectVersion
                    projectDeployment={{
                        enabled: true,
                        id: 21,
                        name: 'Payments',
                        projectDeploymentWorkflows,
                        projectId: 5,
                        projectVersion: 1,
                    }}
                />
            </TooltipProvider>
        </MemoryRouter>
    );

    await userEvent.click(await screen.findByRole('button', {name: 'Next'}));
};

const renderChangeProjectVersionWithSubflowConnections = (
    subflowConnections: ProjectDeploymentWorkflow['connections']
) =>
    renderChangeProjectVersion([
        parentProjectDeploymentWorkflow,
        {connections: subflowConnections, enabled: true, workflowId: 'subflow-v1', workflowUuid: 'subflow-uuid'},
    ]);

const getSubmittedWorkflow = async (workflowId: string) => {
    await waitFor(() => expect(hoisted.updateMutate).toHaveBeenCalledTimes(1));

    const submittedDeployment = hoisted.updateMutate.mock.calls[0][0] as ProjectDeployment;

    return submittedDeployment.projectDeploymentWorkflows?.find(
        (projectDeploymentWorkflow) => projectDeploymentWorkflow.workflowId === workflowId
    );
};

beforeEach(() => {
    vi.clearAllMocks();

    hoisted.workflows = [parentWorkflow, subflowWorkflow];

    environmentStore.setState({currentEnvironmentId: STAGING_ENVIRONMENT});
});

describe('ProjectDeploymentDialog subflow connections', () => {
    it("keeps a subflow's stored connections when the project version changes", async () => {
        await renderChangeProjectVersionWithSubflowConnections([
            {connectionId: 9, workflowConnectionKey: 'googleMail', workflowNodeName: 'googleMail_2'},
        ]);

        await userEvent.click(await screen.findByRole('button', {name: 'Save'}));

        const submittedSubflowWorkflow = await getSubmittedWorkflow('subflow-v2');

        expect(submittedSubflowWorkflow).toEqual(
            expect.objectContaining({
                connections: [{connectionId: 9, workflowConnectionKey: 'googleMail', workflowNodeName: 'googleMail_2'}],
                enabled: true,
            })
        );
    });

    it("applies a grouped connection to the subflow's nodes too", async () => {
        await renderChangeProjectVersionWithSubflowConnections([]);

        await userEvent.click(await screen.findByRole('switch', {name: 'Group Connections'}));
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        const submittedSubflowWorkflow = await getSubmittedWorkflow('subflow-v2');

        expect(submittedSubflowWorkflow).toEqual(
            expect.objectContaining({
                connections: [{connectionId: 7, workflowConnectionKey: 'googleMail', workflowNodeName: 'googleMail_2'}],
                enabled: true,
            })
        );
    });

    it("keeps a nested subflow's stored connections when the project version changes", async () => {
        hoisted.workflows = [parentWorkflow, subflowCallingNestedSubflowWorkflow, nestedSubflowWorkflow];

        await renderChangeProjectVersion([
            parentProjectDeploymentWorkflow,
            {
                connections: [{connectionId: 9, workflowConnectionKey: 'googleMail', workflowNodeName: 'googleMail_2'}],
                enabled: true,
                workflowId: 'subflow-v1',
                workflowUuid: 'subflow-uuid',
            },
            {
                connections: [
                    {connectionId: 11, workflowConnectionKey: 'httpClient', workflowNodeName: 'httpClient_1'},
                ],
                enabled: true,
                workflowId: 'nested-subflow-v1',
                workflowUuid: 'nested-subflow-uuid',
            },
        ]);

        await userEvent.click(await screen.findByRole('button', {name: 'Save'}));

        const submittedNestedSubflowWorkflow = await getSubmittedWorkflow('nested-subflow-v2');

        expect(submittedNestedSubflowWorkflow).toEqual(
            expect.objectContaining({
                connections: [
                    {connectionId: 11, workflowConnectionKey: 'httpClient', workflowNodeName: 'httpClient_1'},
                ],
                enabled: true,
            })
        );
    });

    it("keeps a subflow's stored inputs when the project version changes", async () => {
        hoisted.workflows = [parentWorkflow, subflowWithInputWorkflow];

        await renderChangeProjectVersion([
            {...parentProjectDeploymentWorkflow, inputs: {}},
            {
                connections: [{connectionId: 9, workflowConnectionKey: 'googleMail', workflowNodeName: 'googleMail_2'}],
                enabled: true,
                inputs: {amount: '42'},
                workflowId: 'subflow-v1',
                workflowUuid: 'subflow-uuid',
            },
        ]);

        await userEvent.click(await screen.findByRole('button', {name: 'Save'}));

        const submittedSubflowWorkflow = await getSubmittedWorkflow('subflow-v2');

        expect(submittedSubflowWorkflow).toEqual(expect.objectContaining({enabled: true, inputs: {amount: '42'}}));
    });

    it('keeps the parent and the subflow connections apart when their nodes share a name', async () => {
        hoisted.workflows = [parentWorkflow, subflowSharingParentNodeNameWorkflow];

        await renderChangeProjectVersionWithSubflowConnections([
            {connectionId: 9, workflowConnectionKey: 'googleMail', workflowNodeName: 'googleMail_1'},
        ]);

        await userEvent.click(await screen.findByRole('button', {name: 'Save'}));

        expect((await getSubmittedWorkflow('parent-v2'))?.connections).toEqual([
            {connectionId: 7, workflowConnectionKey: 'googleMail', workflowNodeName: 'googleMail_1'},
        ]);
        expect((await getSubmittedWorkflow('subflow-v2'))?.connections).toEqual([
            {connectionId: 9, workflowConnectionKey: 'googleMail', workflowNodeName: 'googleMail_1'},
        ]);
    });

    it("does not give a newly called subflow the parent's connection when their nodes share a name", async () => {
        hoisted.workflows = [parentWorkflow, subflowSharingParentNodeNameWorkflow];

        await renderChangeProjectVersion([parentProjectDeploymentWorkflow]);

        await userEvent.click(await screen.findByRole('button', {name: 'Save'}));

        expect((await getSubmittedWorkflow('subflow-v2'))?.connections).toEqual([]);
    });

    it('clears a grouped connection when the parent and the subflow hold different stored connections', async () => {
        await renderChangeProjectVersionWithSubflowConnections([
            {connectionId: 9, workflowConnectionKey: 'googleMail', workflowNodeName: 'googleMail_2'},
        ]);

        await userEvent.click(await screen.findByRole('switch', {name: 'Group Connections'}));
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        expect((await getSubmittedWorkflow('parent-v2'))?.connections).toEqual([]);
        expect((await getSubmittedWorkflow('subflow-v2'))?.connections).toEqual([]);
    });

    it('offers Group Connections when only a newly called subflow has connections', async () => {
        hoisted.workflows = [parentWithoutOwnConnectionsWorkflow, subflowWorkflow];

        await renderChangeProjectVersion([
            {connections: [], enabled: true, workflowId: 'parent-v1', workflowUuid: 'parent-uuid'},
        ]);

        expect(await screen.findByRole('switch', {name: 'Group Connections'})).toBeInTheDocument();
    });
});
