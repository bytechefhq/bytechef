import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {PRODUCTION_ENVIRONMENT, STAGING_ENVIRONMENT} from '@/shared/constants';
import {ProjectDeployment, ResponseError, Workflow} from '@/shared/middleware/automation/configuration';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {act, render, screen, userEvent, waitFor} from '@/shared/util/test-utils';
import {QueryClient} from '@tanstack/react-query';
import {ReactNode} from 'react';
import {UseFormSetValue} from 'react-hook-form';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import ProjectDeploymentDialog from '../ProjectDeploymentDialog';

const {DRAFT_PROJECT_VERSION} = vi.hoisted(() => ({DRAFT_PROJECT_VERSION: 2}));

const hoisted = vi.hoisted(() => ({
    appsBlocked: false,
    connections: [] as {id: number}[],
    createMutate: vi.fn(),
    findTestConnectionId: vi.fn(),
    getProjectDeployment: vi.fn(),
    updateMutate: vi.fn(),
    updateMutationProps: undefined as
        {onError?: (error: Error, variables: ProjectDeployment) => void; onSuccess?: () => void} | undefined,
    workflows: [
        {
            id: 'workflow-v1',
            label: 'webhook1',
            tasks: [],
            triggers: [],
            workflowUuid: 'webhook-uuid',
        },
    ] as Workflow[],
}));

vi.mock('@/shared/queries/automation/projectWorkflows.queries', () => ({
    useGetProjectVersionWorkflowsQuery: (_projectId: number, projectVersion: number) => ({
        data:
            projectVersion === DRAFT_PROJECT_VERSION
                ? hoisted.workflows.map(({workflowUuid}) => ({id: 'draft-workflow', workflowUuid}))
                : hoisted.workflows,
        isPending: false,
    }),
    useGetProjectWorkflowsQuery: () => ({data: []}),
}));

vi.mock('@/shared/queries/automation/projects.queries', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/queries/automation/projects.queries')>()),
    useGetProjectQuery: () => ({data: {id: 5, lastProjectVersion: DRAFT_PROJECT_VERSION, name: 'Gmail'}}),
}));

vi.mock('@/shared/queries/automation/connections.queries', () => ({
    useGetWorkspaceConnectionsQuery: () => ({data: hoisted.connections}),
}));

vi.mock('@/shared/hooks/useWorkflowTestConfigurationConnections', () => ({
    default: (latestWorkflows?: Workflow[]) => ({
        findConnectionId: (workflowUuid: string, workflowNodeName: string, workflowConnectionKey: string) =>
            latestWorkflows?.some(
                (workflow) => workflow.id === 'draft-workflow' && workflow.workflowUuid === workflowUuid
            )
                ? hoisted.findTestConnectionId(workflowUuid, workflowNodeName, workflowConnectionKey)
                : undefined,
        isFetched: !!latestWorkflows,
    }),
}));

vi.mock('@/shared/mutations/automation/projectDeployments.mutations', () => ({
    useCreateProjectDeploymentMutation: () => ({isPending: false, mutate: hoisted.createMutate}),
    useUpdateProjectDeploymentMutation: (mutationProps: typeof hoisted.updateMutationProps) => {
        hoisted.updateMutationProps = mutationProps;

        return {isPending: false, mutate: hoisted.updateMutate};
    },
}));

vi.mock('@/shared/middleware/automation/configuration', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/automation/configuration')>()),
    ProjectDeploymentApi: class {
        getProjectDeployment = hoisted.getProjectDeployment;
    },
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
    default: ({
        onDeploymentSelect,
        projectDeployments,
    }: {
        onDeploymentSelect: (deployment: ProjectDeployment) => void;
        projectDeployments?: ProjectDeployment[];
    }) => (
        <>
            {projectDeployments?.map((deployment) => (
                <button key={deployment.id} onClick={() => onDeploymentSelect(deployment)} type="button">
                    {`Select ${deployment.name}`}
                </button>
            ))}
        </>
    ),
}));

vi.mock('@/pages/automation/apps/components/ProjectDeploymentAppsReview', async () => {
    const {useEffect} = await import('react');

    const ProjectDeploymentAppsReviewMock = ({
        disabledWorkflowUuids,
        newProjectVersion,
        onBlockedChange,
    }: {
        disabledWorkflowUuids: string[];
        newProjectVersion: number;
        onBlockedChange: (blocked: boolean) => void;
    }) => {
        useEffect(() => {
            onBlockedChange(hoisted.appsBlocked);
        }, [onBlockedChange]);

        return (
            <>
                <p>{`Apps reviewed for version ${newProjectVersion}`}</p>

                <p>{`Switched off: ${disabledWorkflowUuids.join(', ') || 'none'}`}</p>
            </>
        );
    };

    return {default: ProjectDeploymentAppsReviewMock};
});

vi.mock('../ProjectDeploymentDialogWorkflowsStep', () => ({
    default: ({setValue}: {setValue: UseFormSetValue<ProjectDeployment>}) => (
        <button onClick={() => setValue('projectDeploymentWorkflows.0.enabled', true)} type="button">
            Enable webhook1
        </button>
    ),
}));

const projectDeployments: ProjectDeployment[] = [
    {
        enabled: true,
        environmentId: STAGING_ENVIRONMENT,
        id: 11,
        name: 'Production',
        projectDeploymentWorkflows: [],
        projectId: 5,
        projectVersion: 1,
    },
    {
        enabled: true,
        environmentId: STAGING_ENVIRONMENT,
        id: 12,
        name: 'Staging',
        projectDeploymentWorkflows: [],
        projectId: 5,
        projectVersion: 1,
    },
];

const gmailWorkflow = {
    id: 'workflow-v1',
    label: 'workflow1',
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
    ],
    triggers: [],
    workflowUuid: 'workflow-uuid',
} as Workflow;

const renderNewDeploymentAndSave = async () => {
    render(
        <MemoryRouter>
            <TooltipProvider>
                <ProjectDeploymentDialog projectDeployment={{name: 'Gmail', projectId: 5, projectVersion: 1}} />
            </TooltipProvider>
        </MemoryRouter>
    );

    await userEvent.click(await screen.findByRole('button', {name: 'Next'}));
    await userEvent.click(await screen.findByRole('button', {name: 'Enable webhook1'}));
    await userEvent.click(screen.getByRole('button', {name: 'Save'}));

    await waitFor(() => expect(hoisted.createMutate).toHaveBeenCalledTimes(1));

    return hoisted.createMutate.mock.calls[0][0] as ProjectDeployment;
};

const renderStoredDeploymentAndSave = async (changeProjectVersion: boolean) => {
    render(
        <MemoryRouter>
            <TooltipProvider>
                <ProjectDeploymentDialog
                    changeProjectVersion={changeProjectVersion}
                    projectDeployment={{
                        id: 21,
                        name: 'Gmail',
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
                                workflowId: 'workflow-v0',
                                workflowUuid: 'workflow-uuid',
                            },
                        ],
                        projectId: 5,
                        projectVersion: 1,
                    }}
                />
            </TooltipProvider>
        </MemoryRouter>
    );

    if (changeProjectVersion) {
        await userEvent.click(await screen.findByRole('button', {name: 'Next'}));
    }

    await userEvent.click(await screen.findByRole('button', {name: 'Save'}));

    await waitFor(() => expect(hoisted.updateMutate).toHaveBeenCalledTimes(1));

    return hoisted.updateMutate.mock.calls[0][0] as ProjectDeployment;
};

beforeEach(() => {
    vi.clearAllMocks();

    hoisted.appsBlocked = false;
    hoisted.connections = [];
    hoisted.findTestConnectionId.mockReturnValue(undefined);
    hoisted.workflows = [
        {
            id: 'workflow-v1',
            label: 'webhook1',
            tasks: [],
            triggers: [],
            workflowUuid: 'webhook-uuid',
        },
    ];

    environmentStore.setState({currentEnvironmentId: STAGING_ENVIRONMENT});
});

const renderVersionChange = (initialProjectVersion = 2) =>
    render(
        <MemoryRouter>
            <TooltipProvider>
                <ProjectDeploymentDialog
                    changeProjectVersion
                    initialProjectVersion={initialProjectVersion}
                    projectDeployment={{
                        id: 21,
                        name: 'Gmail',
                        projectDeploymentWorkflows: [
                            {connections: [], enabled: true, workflowId: 'workflow-v0', workflowUuid: 'webhook-uuid'},
                        ],
                        projectId: 5,
                        projectVersion: 1,
                    }}
                />
            </TooltipProvider>
        </MemoryRouter>
    );

describe('ProjectDeploymentDialog', () => {
    it('keeps Save disabled while the review of the apps reports the new version blocked', async () => {
        hoisted.appsBlocked = true;

        renderVersionChange();

        await userEvent.click(await screen.findByRole('button', {name: 'Next'}));

        expect(await screen.findByText('Apps reviewed for version 2')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Save'})).toBeDisabled();
    });

    it('tells the review of the apps which workflows are switched off', async () => {
        hoisted.workflows = [...hoisted.workflows, {...hoisted.workflows[0], id: 'new-v3', workflowUuid: 'new-uuid'}];

        renderVersionChange(3);

        await userEvent.click(await screen.findByRole('button', {name: 'Next'}));

        expect(await screen.findByText('Switched off: new-uuid')).toBeInTheDocument();
    });

    it('enables Save when the review of the apps does not block the new version', async () => {
        renderVersionChange();

        await userEvent.click(await screen.findByRole('button', {name: 'Next'}));

        expect(await screen.findByText('Apps reviewed for version 2')).toBeInTheDocument();

        await waitFor(() => expect(screen.getByRole('button', {name: 'Save'})).toBeEnabled());
    });

    it('deploys a version that has apps and no workflows', async () => {
        hoisted.workflows = [];

        render(
            <MemoryRouter>
                <TooltipProvider>
                    <ProjectDeploymentDialog projectDeployment={{name: 'Orders', projectId: 5, projectVersion: 1}} />
                </TooltipProvider>
            </MemoryRouter>
        );

        await userEvent.click(await screen.findByRole('button', {name: 'Next'}));

        expect(await screen.findByText('This version has no workflows.')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => expect(hoisted.createMutate).toHaveBeenCalledTimes(1));

        expect(hoisted.createMutate.mock.calls[0][0]).toMatchObject({projectDeploymentWorkflows: []});
    });

    it('submits the workflow id after switching between deployments on the same project version', async () => {
        render(
            <MemoryRouter>
                <TooltipProvider>
                    <ProjectDeploymentDialog
                        projectDeployment={{name: 'Webhooks', projectId: 5}}
                        projectDeployments={projectDeployments}
                        projectDeploymentsLoading={false}
                        showTabs
                    />
                </TooltipProvider>
            </MemoryRouter>
        );

        await userEvent.click(await screen.findByRole('button', {name: 'Select Production'}));
        await userEvent.click(screen.getByRole('button', {name: 'Select Staging'}));
        await userEvent.click(screen.getByRole('button', {name: 'Next'}));
        await userEvent.click(await screen.findByRole('button', {name: 'Enable webhook1'}));
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => expect(hoisted.updateMutate).toHaveBeenCalledTimes(1));

        const submittedDeployment = hoisted.updateMutate.mock.calls[0][0] as ProjectDeployment;

        expect(submittedDeployment.id).toBe(12);
        expect(submittedDeployment.projectDeploymentWorkflows).toEqual([
            expect.objectContaining({enabled: true, workflowId: 'workflow-v1'}),
        ]);
    });

    it.each([
        ['the version the dialog was opened for', 3, 3],
        ["the deployment's own version when it was opened for none", undefined, 1],
    ])('saves %s', async (_description, initialProjectVersion, savedProjectVersion) => {
        render(
            <MemoryRouter>
                <TooltipProvider>
                    <ProjectDeploymentDialog
                        changeProjectVersion
                        initialProjectVersion={initialProjectVersion}
                        projectDeployment={projectDeployments[0]}
                    />
                </TooltipProvider>
            </MemoryRouter>
        );

        await userEvent.click(await screen.findByRole('button', {name: 'Next'}));
        await userEvent.click(await screen.findByRole('button', {name: 'Enable webhook1'}));
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => expect(hoisted.updateMutate).toHaveBeenCalledTimes(1));

        expect(hoisted.updateMutate.mock.calls[0][0]).toMatchObject({id: 11, projectVersion: savedProjectVersion});
    });

    it('requires a deployment before leaving the change version tab', async () => {
        render(
            <MemoryRouter>
                <TooltipProvider>
                    <ProjectDeploymentDialog
                        projectDeployment={{name: 'Webhooks', projectId: 5}}
                        projectDeployments={projectDeployments}
                        projectDeploymentsLoading={false}
                        showTabs
                    />
                </TooltipProvider>
            </MemoryRouter>
        );

        expect(await screen.findByRole('button', {name: 'Next'})).toBeDisabled();

        await userEvent.click(screen.getByRole('button', {name: 'Select Production'}));

        expect(screen.getByRole('button', {name: 'Next'})).toBeEnabled();
    });

    it('offers only deployments from the current environment', async () => {
        render(
            <MemoryRouter>
                <TooltipProvider>
                    <ProjectDeploymentDialog
                        projectDeployment={{name: 'Webhooks', projectId: 5}}
                        projectDeployments={[
                            ...projectDeployments,
                            {
                                enabled: true,
                                environmentId: PRODUCTION_ENVIRONMENT,
                                id: 13,
                                name: 'Live',
                                projectDeploymentWorkflows: [],
                                projectId: 5,
                                projectVersion: 1,
                            },
                        ]}
                        projectDeploymentsLoading={false}
                        showTabs
                    />
                </TooltipProvider>
            </MemoryRouter>
        );

        expect(await screen.findByRole('button', {name: 'Select Production'})).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Select Staging'})).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Select Live'})).not.toBeInTheDocument();
    });

    it('prefills a connection picked in the workflow editor Connection tab', async () => {
        hoisted.connections = [{id: 42}];
        hoisted.findTestConnectionId.mockReturnValue(42);
        hoisted.workflows = [gmailWorkflow];

        const submittedDeployment = await renderNewDeploymentAndSave();

        expect(hoisted.findTestConnectionId).toHaveBeenCalledWith('workflow-uuid', 'googleMail_1', 'googleMail');
        expect(submittedDeployment.projectDeploymentWorkflows).toEqual([
            expect.objectContaining({
                connections: [
                    {connectionId: 42, workflowConnectionKey: 'googleMail', workflowNodeName: 'googleMail_1'},
                ],
                enabled: true,
            }),
        ]);
    });

    it('prefills the connections of an agent, which the project workflow list leaves out', async () => {
        hoisted.connections = [{id: 42}];
        hoisted.findTestConnectionId.mockReturnValue(42);
        hoisted.workflows = [{...gmailWorkflow, label: 'Support agent', workflowUuid: 'agent-uuid'}];

        const submittedDeployment = await renderNewDeploymentAndSave();

        expect(hoisted.findTestConnectionId).toHaveBeenCalledWith('agent-uuid', 'googleMail_1', 'googleMail');
        expect(submittedDeployment.projectDeploymentWorkflows?.[0].connections).toEqual([
            {connectionId: 42, workflowConnectionKey: 'googleMail', workflowNodeName: 'googleMail_1'},
        ]);
    });

    it('does not prefill an editor connection that is not available in the deployment environment', async () => {
        hoisted.connections = [{id: 7}];
        hoisted.findTestConnectionId.mockReturnValue(42);
        hoisted.workflows = [gmailWorkflow];

        const submittedDeployment = await renderNewDeploymentAndSave();

        expect(submittedDeployment.projectDeploymentWorkflows).toEqual([
            expect.objectContaining({connections: [], enabled: true}),
        ]);
    });

    it('prefers the editor connection over the stored one when changing the project version', async () => {
        hoisted.connections = [{id: 7}, {id: 42}];
        hoisted.findTestConnectionId.mockReturnValue(42);
        hoisted.workflows = [gmailWorkflow];

        const submittedDeployment = await renderStoredDeploymentAndSave(true);

        expect(hoisted.findTestConnectionId).toHaveBeenCalledWith('workflow-uuid', 'googleMail_1', 'googleMail');
        expect(submittedDeployment.projectDeploymentWorkflows).toEqual([
            expect.objectContaining({
                connections: [
                    {connectionId: 42, workflowConnectionKey: 'googleMail', workflowNodeName: 'googleMail_1'},
                ],
            }),
        ]);
    });

    it('keeps the stored connection when the editor connection is not available in the deployment environment', async () => {
        hoisted.connections = [{id: 7}];
        hoisted.findTestConnectionId.mockReturnValue(42);
        hoisted.workflows = [gmailWorkflow];

        const submittedDeployment = await renderStoredDeploymentAndSave(true);

        expect(submittedDeployment.projectDeploymentWorkflows).toEqual([
            expect.objectContaining({
                connections: [{connectionId: 7, workflowConnectionKey: 'googleMail', workflowNodeName: 'googleMail_1'}],
            }),
        ]);
    });

    it('keeps the stored connection when editing a deployment without changing its version', async () => {
        hoisted.connections = [{id: 7}, {id: 42}];
        hoisted.findTestConnectionId.mockReturnValue(42);
        hoisted.workflows = [gmailWorkflow];

        const submittedDeployment = await renderStoredDeploymentAndSave(false);

        expect(hoisted.findTestConnectionId).not.toHaveBeenCalled();
        expect(submittedDeployment.projectDeploymentWorkflows).toEqual([
            expect.objectContaining({
                connections: [{connectionId: 7, workflowConnectionKey: 'googleMail', workflowNodeName: 'googleMail_1'}],
            }),
        ]);
    });

    it('reloads the deployment after a conflict and saves again with its latest version', async () => {
        const latestProjectDeploymentPromise = Promise.resolve({...projectDeployments[1], enabled: false, version: 4});

        hoisted.getProjectDeployment.mockReturnValue(latestProjectDeploymentPromise);

        render(
            <MemoryRouter>
                <TooltipProvider>
                    <ProjectDeploymentDialog
                        projectDeployment={{name: 'Webhooks', projectId: 5}}
                        projectDeployments={[{...projectDeployments[1], version: 2}]}
                        projectDeploymentsLoading={false}
                        showTabs
                    />
                </TooltipProvider>
            </MemoryRouter>
        );

        await userEvent.click(await screen.findByRole('button', {name: 'Select Staging'}));
        await userEvent.click(screen.getByRole('button', {name: 'Next'}));
        await userEvent.click(await screen.findByRole('button', {name: 'Enable webhook1'}));
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => expect(hoisted.updateMutate).toHaveBeenCalledTimes(1));

        const conflictedDeployment = hoisted.updateMutate.mock.calls[0][0] as ProjectDeployment;

        expect(conflictedDeployment.version).toBe(2);

        act(() => {
            hoisted.updateMutationProps?.onError?.(
                new ResponseError(new Response(null, {status: 409})),
                conflictedDeployment
            );
        });

        expect(
            await screen.findByText('This deployment changed after you opened this dialog. Click Save to try again.')
        ).toBeInTheDocument();
        expect(hoisted.getProjectDeployment).toHaveBeenCalledWith({id: 12});

        await act(async () => {
            await latestProjectDeploymentPromise;
        });

        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => expect(hoisted.updateMutate).toHaveBeenCalledTimes(2));

        const retriedDeployment = hoisted.updateMutate.mock.calls[1][0] as ProjectDeployment;

        expect(retriedDeployment.version).toBe(4);
        expect(retriedDeployment.enabled).toBe(false);
        expect(retriedDeployment.projectDeploymentWorkflows).toEqual([
            expect.objectContaining({enabled: true, workflowId: 'workflow-v1'}),
        ]);
        expect(
            screen.queryByText('This deployment changed after you opened this dialog. Click Save to try again.')
        ).not.toBeInTheDocument();
    });

    it('refreshes the agent deployments after saving a deployment', () => {
        const invalidateQueriesSpy = vi.spyOn(QueryClient.prototype, 'invalidateQueries');

        render(
            <MemoryRouter>
                <TooltipProvider>
                    <ProjectDeploymentDialog
                        projectDeployment={{name: 'Webhooks', projectId: 5}}
                        projectDeployments={[{...projectDeployments[1], version: 2}]}
                        projectDeploymentsLoading={false}
                        showTabs
                    />
                </TooltipProvider>
            </MemoryRouter>
        );

        act(() => {
            hoisted.updateMutationProps?.onSuccess?.();
        });

        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['projectDeployments']});
        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['aiAgentDeployments']});

        invalidateQueriesSpy.mockRestore();
    });

    it('does not show the conflict message for other update errors', async () => {
        hoisted.workflows = [gmailWorkflow];

        const submittedDeployment = await renderStoredDeploymentAndSave(false);

        act(() => {
            hoisted.updateMutationProps?.onError?.(
                new ResponseError(new Response(null, {status: 500})),
                submittedDeployment
            );
        });

        expect(
            screen.queryByText('This deployment changed after you opened this dialog. Click Save to try again.')
        ).not.toBeInTheDocument();
        expect(hoisted.getProjectDeployment).not.toHaveBeenCalled();
    });
});
