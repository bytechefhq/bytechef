import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {render, screen, stubMutation, userEvent, within} from '@/shared/util/test-utils';
import {ReactNode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import ProjectDeploymentApps from '../ProjectDeploymentApps';

const hoisted = vi.hoisted(() => ({
    appInstances: [] as Record<string, unknown>[],
    error: null as Error | null,
    missingNeeds: {} as Record<
        string,
        Array<{key: string; kind: string; label: string; need: object; needHash: string}>
    >,
    scopes: [] as string[],
}));

vi.mock('@/shared/edition/useEeEdition', () => ({default: () => true}));

vi.mock('@/pages/automation/apps/hooks/useAppWorkspaceScopes', () => ({
    default:
        (targets: {environmentId: string; workspaceId: string}[], scope: string) =>
        (workspaceId: string, environmentId: string) =>
            targets.some((target) => target.workspaceId === workspaceId && target.environmentId === environmentId) &&
            hoisted.scopes.includes(scope),
}));

vi.mock('@/shared/middleware/graphql', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql')),
    useAppMissingNeedsQuery: vi.fn((variables: {appInstanceId: string}, options: {enabled?: boolean}) => ({
        data: options?.enabled === false ? undefined : {appMissingNeeds: hoisted.missingNeeds[variables.appInstanceId]},
    })),
    useAppVersionsQuery: vi.fn((variables: {appId: string}, options: {enabled?: boolean}) => ({
        data:
            options?.enabled === false
                ? undefined
                : {
                      appVersions: [
                          {
                              appId: variables.appId,
                              gitCommitSha: 'abcdef1234567890abcdef1234567890abcdef12',
                              id: '1',
                              projectVersion: 7,
                          },
                      ],
                  },
    })),
    useEnableAppInstanceMutation: vi.fn(),
    useProjectDeploymentAppsQuery: vi.fn((_variables: unknown, options: {enabled?: boolean}) => ({
        data: options?.enabled === false ? undefined : {projectDeploymentApps: hoisted.appInstances},
        error: hoisted.error,
        isLoading: false,
    })),
    useRetryAppReleaseMutation: vi.fn(),
}));

vi.mock('@/pages/automation/apps/components/DeployedAppPanel', () => ({
    default: ({appInstance}: {appInstance: {app: {name: string}}}) => (
        <div data-testid="deployed-app-panel">{appInstance.app.name}</div>
    ),
}));

vi.mock('@/pages/automation/apps/components/AppNeedsConfirmDialog', () => ({
    default: ({missingNeeds, projectVersion}: {missingNeeds: Array<{label: string}>; projectVersion: number}) => (
        <div data-testid="app-needs-confirm-dialog">{`${projectVersion}: ${missingNeeds.map((missingNeed) => missingNeed.label).join(', ')}`}</div>
    ),
}));

const {
    useAppMissingNeedsQuery,
    useEnableAppInstanceMutation,
    useProjectDeploymentAppsQuery,
    useRetryAppReleaseMutation,
} = await import('@/shared/middleware/graphql');

const enableMutation = stubMutation(vi.mocked(useEnableAppInstanceMutation));
const retryMutation = stubMutation(vi.mocked(useRetryAppReleaseMutation));

const release = (overrides: Record<string, unknown>) => ({
    appVersion: {gitCommitSha: null, gitRef: null, id: 'v', projectVersion: 7},
    createdBy: null,
    createdDate: null,
    current: false,
    errorMessage: null,
    finishedDate: null,
    gitCommitSha: null,
    id: 'r',
    provider: 'VERCEL',
    status: 'READY',
    url: null,
    ...overrides,
});

const appInstance = (overrides: Record<string, unknown>) => ({
    app: {id: '1', name: 'App', status: 'ACTIVE'},
    currentDeployment: null,
    deploymentConnectionId: null,
    deploymentProviderAvailable: true,
    deployments: [],
    enabled: true,
    environmentId: '2',
    hostingTarget: 'BYTECHEF',
    id: '10',
    inVersion: true,
    movedLinks: [],
    name: 'Billing Production',
    projectDeploymentId: '50',
    projectVersion: 7,
    secretKeyHint: null,
    secretKeyLastUsedDate: null,
    url: null,
    userAuthMode: 'NONE',
    visibility: 'WORKSPACE',
    workspaceId: '7',
    ...overrides,
});

const projectDeployment = {
    enabled: true,
    environmentId: 2,
    id: 50,
    name: 'Billing Production',
    projectId: 3,
    projectVersion: 7,
};

const renderApps = (apps: ReactNode) => render(<TooltipProvider>{apps}</TooltipProvider>);

const getRow = (name: string) => screen.getByRole('listitem', {name});

describe('ProjectDeploymentApps', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        useWorkspaceStore.setState({currentWorkspaceId: 7});

        hoisted.error = null;
        hoisted.scopes = ['APP_VIEW', 'APP_DEPLOY', 'APP_MANAGE'];
        hoisted.missingNeeds = {
            '12': [
                {key: 'stock', kind: 'TABLE', label: 'table stock', need: {tableName: 'stock'}, needHash: 'hash-stock'},
            ],
        };
        hoisted.appInstances = [
            appInstance({app: {id: '1', name: 'Invoice approvals', status: 'ACTIVE'}, id: '11'}),
            appInstance({
                app: {id: '2', name: 'Customer portal', status: 'ACTIVE'},
                currentDeployment: release({
                    appVersion: {gitCommitSha: 'a', gitRef: null, id: 'v6', projectVersion: 6},
                    current: true,
                    id: 'r6',
                }),
                deploymentConnectionId: '5',
                deployments: [
                    release({
                        appVersion: {gitCommitSha: 'b', gitRef: null, id: 'v7', projectVersion: 7},
                        errorMessage: 'The build failed',
                        id: 'r7',
                        status: 'FAILED',
                    }),
                ],
                hostingTarget: 'VERCEL',
                id: '13',
                url: 'https://portal.example.com',
            }),
            appInstance({app: {id: '3', name: 'Stock overview', status: 'ACTIVE'}, enabled: false, id: '12'}),
            appInstance({
                app: {id: '4', name: 'Field reports', status: 'ACTIVE'},
                hostingTarget: 'SELF_HOSTED',
                id: '14',
                url: 'https://field.example.com',
            }),
            appInstance({
                app: {id: '5', name: 'Old screen', status: 'ACTIVE'},
                enabled: false,
                id: '15',
                inVersion: false,
            }),
        ];
    });

    it('shows each app with its switch, what is live, what needs setup, a failed release and a hand deploy', () => {
        renderApps(<ProjectDeploymentApps projectDeployment={projectDeployment} />);

        const invoiceRow = getRow('Invoice approvals');

        expect(within(invoiceRow).getByRole('switch', {name: 'Enable app Invoice approvals'})).toBeChecked();
        expect(within(invoiceRow).getByText('v7 live')).toBeInTheDocument();
        expect(within(invoiceRow).getByRole('link', {name: 'Open'})).toHaveAttribute(
            'href',
            '/app-viewer.html?instance=11'
        );

        const portalRow = getRow('Customer portal');

        expect(within(portalRow).getByText('v6 online, v7 failed')).toBeInTheDocument();
        expect(within(portalRow).getByText('The build failed')).toBeInTheDocument();
        expect(within(portalRow).getByRole('button', {name: 'Retry'})).toBeInTheDocument();
        expect(within(portalRow).getByRole('link', {name: 'Open'})).toHaveAttribute(
            'href',
            'https://portal.example.com/'
        );

        const stockRow = getRow('Stock overview');

        expect(within(stockRow).getByText('Needs setup: table "stock"')).toBeInTheDocument();
        expect(within(stockRow).getByRole('switch', {name: 'Enable app Stock overview'})).toBeDisabled();
        expect(within(stockRow).queryByRole('link', {name: 'Open'})).not.toBeInTheDocument();

        expect(within(getRow('Field reports')).getByText('Deploy v7 by hand: commit abcdef1')).toBeInTheDocument();

        const oldRow = getRow('Old screen');

        expect(within(oldRow).getByText('Not in this version')).toBeInTheDocument();
        expect(within(oldRow).getByRole('switch', {name: 'Enable app Old screen'})).toBeDisabled();
    });

    it('says on the row of a live app which link moved and lets a manager confirm it again', async () => {
        hoisted.missingNeeds['11'] = [
            {key: 'requests', kind: 'TABLE', label: 'table requests', need: {}, needHash: 'hash-requests'},
        ];
        hoisted.appInstances = [
            appInstance({
                app: {id: '1', name: 'Invoice approvals', status: 'ACTIVE'},
                id: '11',
                movedLinks: [
                    {key: 'requests', linkColumn: 'customer'},
                    {key: 'requests', linkColumn: 'supplier'},
                ],
            }),
        ];

        renderApps(<ProjectDeploymentApps projectDeployment={projectDeployment} />);

        const invoiceRow = within(getRow('Invoice approvals'));

        expect(invoiceRow.getByText('v7 live')).toBeInTheDocument();
        expect(invoiceRow.getByRole('switch')).toBeEnabled();
        expect(
            invoiceRow.getByText(
                'Table "requests": the columns customer and supplier no longer link to the confirmed tables. The app cannot use the table until you confirm it again.'
            )
        ).toBeInTheDocument();

        await userEvent.click(invoiceRow.getByRole('button', {name: 'Confirm again'}));

        expect(screen.getByTestId('app-needs-confirm-dialog')).toHaveTextContent('7: table requests');
    });

    it('lets a manager confirm a moved link of a standalone app again', async () => {
        hoisted.missingNeeds['13'] = [
            {key: 'requests', kind: 'TABLE', label: 'table requests', need: {}, needHash: 'hash-requests'},
        ];
        hoisted.appInstances = [
            appInstance({
                app: {id: '2', name: 'Customer portal', status: 'ACTIVE'},
                hostingTarget: 'SELF_HOSTED',
                id: '13',
                movedLinks: [{key: 'requests', linkColumn: 'customer'}],
            }),
        ];

        renderApps(<ProjectDeploymentApps projectDeployment={projectDeployment} />);

        const portalRow = within(getRow('Customer portal'));

        expect(
            portalRow.getByText(/^Table "requests": the column customer no longer links to the confirmed table\./)
        ).toBeInTheDocument();

        await userEvent.click(portalRow.getByRole('button', {name: 'Confirm again'}));

        expect(screen.getByTestId('app-needs-confirm-dialog')).toHaveTextContent('7: table requests');
    });

    it('tells someone who may not manage apps who can confirm a moved link again', () => {
        hoisted.scopes = ['APP_VIEW'];
        hoisted.appInstances = [
            appInstance({
                app: {id: '1', name: 'Invoice approvals', status: 'ACTIVE'},
                id: '11',
                movedLinks: [{key: 'requests', linkColumn: 'customer'}],
            }),
        ];

        renderApps(<ProjectDeploymentApps projectDeployment={projectDeployment} />);

        const invoiceRow = within(getRow('Invoice approvals'));

        expect(
            invoiceRow.getByText(
                /^Table "requests": the column customer no longer links to the confirmed table\. .*APP_MANAGE there\.$/
            )
        ).toBeInTheDocument();
        expect(invoiceRow.queryByRole('button', {name: 'Confirm again'})).not.toBeInTheDocument();
    });

    it('asks for no missing needs of a live app without a moved link', () => {
        renderApps(<ProjectDeploymentApps projectDeployment={projectDeployment} />);

        const askedAppInstanceIds = vi
            .mocked(useAppMissingNeedsQuery)
            .mock.calls.filter(([, options]) => options?.enabled)
            .map(([variables]) => variables.appInstanceId);

        expect(new Set(askedAppInstanceIds)).toEqual(new Set(['12']));
    });

    it('calls no app live and opens none while the deployment is switched off', () => {
        renderApps(<ProjectDeploymentApps projectDeployment={{...projectDeployment, enabled: false}} />);

        expect(within(getRow('Invoice approvals')).getByText('Off: the deployment is off')).toBeInTheDocument();
        expect(within(getRow('Stock overview')).getByText('Needs setup: table "stock"')).toBeInTheDocument();
        expect(screen.queryByText(/live|online/)).not.toBeInTheDocument();
        expect(screen.queryByRole('link', {name: 'Open'})).not.toBeInTheDocument();
    });

    it('keeps a failed release and a release by hand in view while the deployment is switched off', async () => {
        renderApps(<ProjectDeploymentApps projectDeployment={{...projectDeployment, enabled: false}} />);

        const portalRow = getRow('Customer portal');

        expect(within(portalRow).getByText('Off: the deployment is off. v7 failed')).toBeInTheDocument();
        expect(within(portalRow).getByText('The build failed')).toBeInTheDocument();

        await userEvent.click(within(portalRow).getByRole('button', {name: 'Retry'}));

        expect(retryMutation.mutate).toHaveBeenCalledWith({appInstanceId: '13'});

        expect(
            within(getRow('Field reports')).getByText('Off: the deployment is off. Deploy v7 by hand: commit abcdef1')
        ).toBeInTheDocument();
    });

    it.each([
        ['SUSPENDED', 'Suspended'],
        ['ARCHIVED', 'Archived'],
    ])('calls an app with the status %s by it and does not open it', (status, text) => {
        hoisted.appInstances = [appInstance({app: {id: '1', name: 'Invoice approvals', status}, id: '11'})];

        renderApps(<ProjectDeploymentApps projectDeployment={projectDeployment} />);

        expect(within(getRow('Invoice approvals')).getByText(text)).toBeInTheDocument();
        expect(screen.queryByRole('link', {name: 'Open'})).not.toBeInTheDocument();
    });

    it('calls an app that was never activated live, as the server lets it run', () => {
        hoisted.appInstances = [appInstance({app: {id: '1', name: 'Invoice approvals', status: 'DRAFT'}, id: '11'})];

        renderApps(<ProjectDeploymentApps projectDeployment={projectDeployment} />);

        expect(within(getRow('Invoice approvals')).getByText('v7 live')).toBeInTheDocument();
        expect(screen.getByRole('link', {name: 'Open'})).toBeInTheDocument();
    });

    it('switches off an app that left the version while it was on', async () => {
        hoisted.appInstances = [
            appInstance({app: {id: '5', name: 'Old screen', status: 'ACTIVE'}, id: '15', inVersion: false}),
        ];

        renderApps(<ProjectDeploymentApps projectDeployment={projectDeployment} />);

        await userEvent.click(within(getRow('Old screen')).getByRole('switch'));

        expect(enableMutation.mutate).toHaveBeenCalledWith({enable: false, id: '15'});
    });

    it('switches an app and retries the release of a failed one', async () => {
        renderApps(<ProjectDeploymentApps projectDeployment={projectDeployment} />);

        await userEvent.click(within(getRow('Invoice approvals')).getByRole('switch'));

        expect(enableMutation.mutate).toHaveBeenCalledWith({enable: false, id: '11'});

        await userEvent.click(within(getRow('Customer portal')).getByRole('button', {name: 'Retry'}));

        expect(retryMutation.mutate).toHaveBeenCalledWith({appInstanceId: '13'});
    });

    it('opens the panel of a deployed app from the menu of its row', async () => {
        renderApps(<ProjectDeploymentApps projectDeployment={projectDeployment} />);

        await userEvent.click(within(getRow('Customer portal')).getByRole('button', {name: 'More App Actions'}));
        await userEvent.click(await screen.findByRole('menuitem', {name: 'Details'}));

        expect(screen.getByTestId('deployed-app-panel')).toHaveTextContent('Customer portal');
    });

    it('opens the panel of a deployed app and the setup of its needs', async () => {
        renderApps(<ProjectDeploymentApps projectDeployment={projectDeployment} />);

        await userEvent.click(within(getRow('Customer portal')).getByRole('button', {name: 'Customer portal'}));

        expect(screen.getByTestId('deployed-app-panel')).toHaveTextContent('Customer portal');

        await userEvent.click(within(getRow('Stock overview')).getByRole('button', {name: 'Set up'}));

        expect(screen.getByTestId('app-needs-confirm-dialog')).toHaveTextContent('7: table stock');
    });

    it('offers no switch or Retry without APP_DEPLOY in the environment of the deployment', () => {
        hoisted.scopes = ['APP_VIEW'];

        renderApps(<ProjectDeploymentApps projectDeployment={projectDeployment} />);

        expect(within(getRow('Invoice approvals')).getByRole('switch')).toBeDisabled();
        expect(within(getRow('Customer portal')).queryByRole('button', {name: 'Retry'})).not.toBeInTheDocument();
    });

    it('says under its heading that the apps could not be loaded', () => {
        hoisted.appInstances = [];
        hoisted.error = new Error('Not available');

        renderApps(<ProjectDeploymentApps projectDeployment={projectDeployment} title="Apps" />);

        expect(screen.getByRole('alert')).toHaveTextContent('The apps of this deployment could not be loaded.');
    });

    it('asks for the apps only with APP_VIEW in the environment of the deployment', () => {
        hoisted.scopes = [];

        const {container} = renderApps(<ProjectDeploymentApps projectDeployment={projectDeployment} />);

        expect(vi.mocked(useProjectDeploymentAppsQuery)).toHaveBeenCalledWith(
            {projectDeploymentId: '50'},
            expect.objectContaining({enabled: false})
        );
        expect(container).toBeEmptyDOMElement();
    });
});
