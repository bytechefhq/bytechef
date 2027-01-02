import {AppAgentType} from '@/pages/automation/apps/hooks/useAppAgents';
import {toAppAgent} from '@/pages/automation/apps/tests/appAgentFixtures';
import {render, screen, stubMutation, userEvent, within} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import DeployedAppPanel from '../DeployedAppPanel';

const hoisted = vi.hoisted(() => ({
    agentsFailing: false,
    appInstanceAgents: [] as AppAgentType[],
    confirmedNeeds: [] as Record<string, unknown>[],
    listScopes: {apiCollections: true, connections: true, projectDeployments: true, projects: true, tables: true},
    missingNeeds: [] as Record<string, unknown>[],
}));

vi.mock('@/pages/automation/apps/hooks/useAppNeedListScopes', () => ({
    default: vi.fn(() => hoisted.listScopes),
}));

vi.mock('@/shared/middleware/graphql', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql')),
    useAppConfirmedNeedsQuery: vi.fn(() => ({
        data: {
            appConfirmedNeeds: {
                appInstanceId: '13',
                needs: hoisted.confirmedNeeds.map((confirmedNeed) => ({
                    liveNeeds: confirmedNeed.usedByLiveVersion ? [confirmedNeed.need] : [],
                    ...confirmedNeed,
                })),
            },
        },
        error: null,
        isLoading: false,
    })),
    useAppInstanceAgentsQuery: vi.fn(() => ({
        data: hoisted.agentsFailing ? undefined : {appInstanceAgents: hoisted.appInstanceAgents},
        isError: hoisted.agentsFailing,
    })),
    useAppMissingNeedsQuery: vi.fn(() => ({data: {appMissingNeeds: hoisted.missingNeeds}})),
    useDataTablesQuery: vi.fn((_variables: unknown, options: {enabled?: boolean}) => ({
        data: options?.enabled === false ? undefined : {dataTables: [{baseName: 'stock', columns: [], id: '40'}]},
    })),
    useDeleteDormantAppMutation: vi.fn(),
    useEnableAppInstanceMutation: vi.fn(),
    useWithdrawAppNeedMutation: vi.fn(),
}));

vi.mock('@/shared/queries/automation/projectDeployments.queries', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/queries/automation/projectDeployments.queries')),
    useGetWorkspaceProjectDeploymentsQuery: vi.fn(() => ({data: [{id: 91, name: 'Shared Production', projectId: 4}]})),
}));

vi.mock('@/shared/queries/automation/connections.queries', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/queries/automation/connections.queries')),
    useGetWorkspaceConnectionsQuery: vi.fn(() => ({data: []})),
}));

vi.mock('@/ee/shared/mutations/automation/apiCollections.queries', () => ({
    useGetApiCollectionsQuery: vi.fn(() => ({data: []})),
}));

vi.mock('@/pages/automation/apps/hooks/useAppWorkflowNames', () => ({
    default: () => ({
        workflowItems: [],
        workflowLabel: ({workflowUuid}: {workflowUuid: string}) => `Shared / ${workflowUuid}`,
    }),
}));

vi.mock('@/pages/automation/apps/components/AppReleasesList', () => ({
    default: ({appInstanceId, canDeploy}: {appInstanceId: string; canDeploy?: boolean}) => (
        <div data-testid="app-releases-list">{`${appInstanceId} ${canDeploy ? 'can deploy' : 'cannot deploy'}`}</div>
    ),
}));

vi.mock('@/pages/automation/apps/components/AppInstanceDialog', () => ({
    default: () => <div data-testid="app-instance-dialog" />,
}));

vi.mock('@/pages/automation/apps/components/AppInstanceShareDialog', () => ({
    default: () => <div data-testid="app-instance-share-dialog" />,
}));

vi.mock('@/pages/automation/apps/components/AppInstanceConfigurationDialog', () => ({
    default: () => <div data-testid="app-instance-configuration-dialog" />,
}));

vi.mock('@/pages/automation/apps/components/AppInstanceDeploymentSettingsDialog', () => ({
    default: () => <div data-testid="app-instance-deployment-settings-dialog" />,
}));

vi.mock('@/pages/automation/apps/components/AppRotateKeyDialog', () => ({
    default: () => <div data-testid="app-rotate-key-dialog" />,
}));

const {useDataTablesQuery, useDeleteDormantAppMutation, useEnableAppInstanceMutation, useWithdrawAppNeedMutation} =
    await import('@/shared/middleware/graphql');

const enableMutation = stubMutation(vi.mocked(useEnableAppInstanceMutation));

const withdrawMutation = stubMutation(vi.mocked(useWithdrawAppNeedMutation));
const deleteDormantMutation = stubMutation(vi.mocked(useDeleteDormantAppMutation));

const standaloneInstance = {
    app: {id: '2', name: 'Customer portal', status: 'ACTIVE'},
    currentDeployment: null,
    deploymentConnectionId: '5',
    deploymentProviderAvailable: true,
    deployments: [],
    enabled: true,
    environmentId: '2',
    hostingTarget: 'VERCEL',
    id: '13',
    inVersion: true,
    movedLinks: [],
    name: 'Billing Production',
    projectDeploymentId: '50',
    projectVersion: 7,
    secretKeyHint: 'x9Q2',
    secretKeyLastUsedDate: null,
    url: 'https://portal.example.com',
    userAuthMode: 'REQUIRED',
    visibility: 'PRIVATE',
    workspaceId: '7',
} as never;

const renderPanel = (props: Partial<Parameters<typeof DeployedAppPanel>[0]> = {}) =>
    render(
        <DeployedAppPanel
            appInstance={standaloneInstance}
            canDeploy={true}
            canManage={true}
            onOpenChange={vi.fn()}
            open={true}
            {...props}
        />
    );

describe('DeployedAppPanel', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        hoisted.listScopes = {
            apiCollections: true,
            connections: true,
            projectDeployments: true,
            projects: true,
            tables: true,
        };
        hoisted.agentsFailing = false;
        hoisted.appInstanceAgents = [];
        hoisted.missingNeeds = [];

        hoisted.confirmedNeeds = [
            {
                coveredByOtherRow: false,
                fillingId: '40',
                key: 'stock',
                kind: 'TABLE',
                movedLinkColumns: [],
                need: {
                    columns: {name: 'STRING'},
                    operations: ['READ'],
                    ownerColumn: null,
                    serverSetValues: {},
                    tableName: 'stock',
                    writableColumns: [],
                },
                needHash: 'hash-stock',
                usedByLiveVersion: true,
            },
            {
                coveredByOtherRow: false,
                fillingId: '91',
                key: 'notify',
                kind: 'WORKFLOW',
                movedLinkColumns: [],
                need: {projectUuid: 'project-4', workflowUuid: 'notify-workflow'},
                needHash: 'hash-notify',
                usedByLiveVersion: false,
            },
        ];
    });

    it('shows the address, key, sign-in, sharing, configuration and releases of a standalone app', () => {
        renderPanel();

        expect(
            within(screen.getByRole('region', {name: 'Address'})).getByText('https://portal.example.com')
        ).toBeInTheDocument();
        expect(
            within(screen.getByRole('region', {name: 'Key'})).getByText('The key ends in x9Q2.')
        ).toBeInTheDocument();
        expect(within(screen.getByRole('region', {name: 'Sign-in'})).getByText('Required')).toBeInTheDocument();
        expect(
            within(screen.getByRole('region', {name: 'Sharing'})).getByText('Only the people it is shared with')
        ).toBeInTheDocument();
        expect(
            within(screen.getByRole('region', {name: 'Configuration'})).getByRole('button', {name: 'Configure'})
        ).toBeInTheDocument();
        expect(screen.getByTestId('app-releases-list')).toHaveTextContent('13 can deploy');
        expect(screen.getByRole('switch', {name: 'Enable app Customer portal'})).toBeChecked();
    });

    it.each([
        [false, true, /its calls that need it fail at once/],
        [true, true, /Another confirmed need covers what the live version uses, so its calls keep working/],
        [false, false, /The live version does not use it/],
    ])(
        'says what withdrawing does: covered by another %s, used by the live version %s',
        async (coveredByOtherRow, usedByLiveVersion, message) => {
            hoisted.confirmedNeeds = [{...hoisted.confirmedNeeds[0], coveredByOtherRow, usedByLiveVersion}];

            renderPanel();

            await userEvent.click(screen.getByRole('button', {name: 'Withdraw'}));

            expect(screen.getByRole('alertdialog')).toHaveTextContent(message);
        }
    );

    it('switches off an app that left the version while it was on, and does not switch it on again', async () => {
        const dormantInstance = {...(standaloneInstance as object), inVersion: false} as never;

        const {rerender} = renderPanel({appInstance: dormantInstance});

        await userEvent.click(screen.getByRole('switch', {name: 'Enable app Customer portal'}));

        expect(enableMutation.mutate).toHaveBeenCalledWith({enable: false, id: '13'});

        rerender(
            <DeployedAppPanel
                appInstance={{...(dormantInstance as object), enabled: false} as never}
                canDeploy={true}
                canManage={true}
                onOpenChange={vi.fn()}
                open={true}
            />
        );

        expect(screen.getByRole('switch', {name: 'Enable app Customer portal'})).toBeDisabled();
    });

    it('shows the deployment of a confirmed agent and what it can do', () => {
        const confirmedAgent = {
            ...hoisted.confirmedNeeds[1],
            key: 'support',
            kind: 'AGENT',
            need: {label: 'Support agent', projectUuid: 'project-4', workflowUuid: 'agent-41'},
            needHash: 'hash-support',
            usedByLiveVersion: true,
        };

        hoisted.appInstanceAgents = [toAppAgent()];
        hoisted.confirmedNeeds = [
            confirmedAgent,
            {
                ...confirmedAgent,
                fillingId: null,
                key: 'dunning',
                need: {label: 'Dunning agent', projectUuid: 'project-3', workflowUuid: 'agent-31'},
                needHash: 'hash-dunning',
            },
        ];

        renderPanel();

        const supportItem = screen.getByRole('listitem', {name: 'Shared / agent-41'});

        expect(within(supportItem).getByText('Filled with Shared Production')).toBeInTheDocument();
        expect(within(supportItem).getByText('Slack: Send message')).toBeInTheDocument();

        const dunningItem = screen.getByRole('listitem', {name: 'Shared / agent-31'});

        expect(within(dunningItem).getByText('Filled with this deployment')).toBeInTheDocument();
        expect(within(dunningItem).queryByText('Slack: Send message')).not.toBeInTheDocument();
    });

    it('tells two confirmed needs with the same agent apart by their keys', () => {
        const confirmedAgent = {
            ...hoisted.confirmedNeeds[1],
            key: 'support',
            kind: 'AGENT',
            need: {label: 'Support agent', projectUuid: 'project-4', workflowUuid: 'agent-41'},
            needHash: 'hash-support',
        };

        hoisted.confirmedNeeds = [confirmedAgent, {...confirmedAgent, key: 'sales'}];

        renderPanel();

        const [supportItem, salesItem] = screen.getAllByRole('listitem', {name: 'Shared / agent-41'});

        expect(within(supportItem).getByText('Key: support')).toBeInTheDocument();
        expect(within(salesItem).getByText('Key: sales')).toBeInTheDocument();
    });

    it('says that what a confirmed agent can do could not be loaded, and nothing at a workflow', () => {
        hoisted.agentsFailing = true;
        hoisted.confirmedNeeds = [
            hoisted.confirmedNeeds[1],
            {
                ...hoisted.confirmedNeeds[1],
                key: 'support',
                kind: 'AGENT',
                need: {label: 'Support agent', projectUuid: 'project-4', workflowUuid: 'agent-41'},
                needHash: 'hash-support',
            },
        ];

        renderPanel();

        expect(screen.getAllByText('What this agent can do could not be loaded.')).toHaveLength(1);
    });

    it('lists the confirmed needs, marks the ones the live version does not use and withdraws one', async () => {
        renderPanel();

        const confirmedNeeds = screen.getByRole('region', {name: 'Confirmed needs'});

        const stockItem = within(confirmedNeeds).getByRole('listitem', {name: 'table stock'});

        expect(within(stockItem).getByText(/Filled with stock/)).toBeInTheDocument();
        expect(within(stockItem).queryByText('Not used by the live version')).not.toBeInTheDocument();

        const notifyItem = within(confirmedNeeds).getByRole('listitem', {name: 'Shared / notify-workflow'});

        expect(within(notifyItem).getByText(/Filled with Shared Production/)).toBeInTheDocument();
        expect(within(notifyItem).getByText('Not used by the live version')).toBeInTheDocument();

        await userEvent.click(within(notifyItem).getByRole('button', {name: 'Withdraw'}));
        await userEvent.click(screen.getByRole('button', {name: 'Withdraw need'}));

        expect(withdrawMutation.mutate).toHaveBeenCalledWith({
            appInstanceId: '13',
            key: 'notify',
            kind: 'WORKFLOW',
            needHash: 'hash-notify',
        });
    });

    it('shows the links of a confirmed table and does not split a name that has a semicolon', () => {
        hoisted.confirmedNeeds = [
            {
                ...hoisted.confirmedNeeds[0],
                need: {
                    columns: {customer: 'LINK'},
                    links: {
                        customer: {columns: {name: 'STRING'}, labelColumn: 'name', tableName: 'cust\u202Eomers; all'},
                    },
                    operations: ['READ'],
                    tableName: 'stock',
                    writableColumns: [],
                },
            },
        ];

        renderPanel();

        const stockItem = screen.getByRole('listitem', {name: 'table stock'});

        expect(
            within(stockItem).getByText('link customer: cust<U+202E>omers; all (name (STRING)), label: name')
        ).toBeInTheDocument();
        expect(
            within(stockItem).getByText(
                "With each row, the app also shows name of its entry in 'cust<U+202E>omers; all' (column 'customer')."
            )
        ).toBeInTheDocument();
    });

    it('says who reaches the rows of a confirmed table of a standalone app, and that it needs sign-in', () => {
        hoisted.confirmedNeeds = [
            {
                ...hoisted.confirmedNeeds[0],
                need: {
                    columns: {created_by: 'NUMBER', customer: 'LINK'},
                    links: {customer: {columns: {name: 'STRING'}, labelColumn: 'name', tableName: 'customers'}},
                    operations: ['CREATE', 'READ'],
                    serverSetValues: {created_by: {type: 'CALLER_ID'}},
                    tableName: 'stock',
                    writableColumns: ['customer'],
                },
            },
        ];

        const toInstance = (overrides: object) => ({...(standaloneInstance as object), ...overrides}) as never;

        const {unmount} = renderPanel({appInstance: toInstance({userAuthMode: 'NONE'})});

        const stockItem = within(screen.getByRole('listitem', {name: 'table stock'}));

        expect(stockItem.getByText('Whoever the app lets in can see and add these rows.')).toBeInTheDocument();
        expect(
            stockItem.getByText('This table needs sign-in, which is switched off for this app.')
        ).toBeInTheDocument();
        expect(
            stockItem.getByText(
                "Whoever the app lets in can search and see every entry in 'customers' (name), to choose one."
            )
        ).toBeInTheDocument();

        unmount();

        renderPanel({appInstance: toInstance({hostingTarget: 'BYTECHEF', userAuthMode: 'NONE'})});

        expect(screen.queryByText(/Whoever the app lets in/)).not.toBeInTheDocument();
        expect(screen.queryByText(/needs sign-in/)).not.toBeInTheDocument();
    });

    describe('for a table the live versions use in another way than it was confirmed', () => {
        const openSentence = 'Whoever the app lets in can see and add these rows.';

        const openSearchSentence =
            "Whoever the app lets in can search and see every entry in 'customers' (name), to choose one.";

        const ownedSearchSentence =
            "Everyone who can use the app can search and see every entry in 'customers' (name), to choose one.";

        const shownSentence = "With each row, the app also shows name of its entry in 'customers' (column 'customer').";

        const signInSentence = 'This table needs sign-in, which is switched off for this app.';

        const openNeed = {
            columns: {customer: 'LINK', owner_id: 'STRING'},
            links: {customer: {columns: {name: 'STRING'}, labelColumn: 'name', tableName: 'customers'}},
            operations: ['CREATE', 'READ'],
            ownerColumn: null,
            tableName: 'stock',
            writableColumns: ['customer'],
        };

        const ownedNeed = {...openNeed, ownerColumn: 'owner_id'};

        const getSentences = (need: object, liveNeeds: object[], hostingTarget = 'VERCEL') => {
            hoisted.confirmedNeeds = [
                {...hoisted.confirmedNeeds[0], liveNeeds, need, usedByLiveVersion: liveNeeds.length > 0},
            ];

            renderPanel({
                appInstance: {...(standaloneInstance as object), hostingTarget, userAuthMode: 'NONE'} as never,
            });

            return within(screen.getByRole('listitem', {name: 'table stock'}))
                .getAllByRole('listitem')
                .map((item) => item.textContent);
        };

        it('describes an added owner column', () => {
            expect(getSentences(openNeed, [ownedNeed])).toEqual([signInSentence, shownSentence, ownedSearchSentence]);
        });

        it('describes what was confirmed when no live version uses it, as after a removed owner column', () => {
            expect(getSentences(ownedNeed, [])).toEqual([signInSentence, shownSentence, ownedSearchSentence]);
            expect(screen.getByText('Not used by the live version')).toBeInTheDocument();
        });

        it('describes both of two live versions and says nothing twice', () => {
            expect(getSentences(openNeed, [openNeed, ownedNeed])).toEqual([
                openSentence,
                signInSentence,
                shownSentence,
                openSearchSentence,
                ownedSearchSentence,
            ]);
        });

        describe('with files', () => {
            const openFilesSentence = 'Whoever the app lets in can open these files.';

            const ownFilesSentence =
                'Through this use of the table, only the person whose row it is can open the file.';

            const openFileNeed = {
                columns: {owner_id: 'STRING', photo: 'FILE'},
                operations: ['READ'],
                ownerColumn: null,
                tableName: 'stock',
                writableColumns: [],
            };

            const ownedFileNeed = {...openFileNeed, ownerColumn: 'owner_id'};

            it('says that files stay private when every live version keeps the rows apart', () => {
                expect(getSentences(openFileNeed, [ownedFileNeed, ownedFileNeed])).toEqual([
                    signInSentence,
                    ownFilesSentence,
                ]);
            });

            it.each([
                ['first', [openFileNeed, ownedFileNeed]],
                ['second', [ownedFileNeed, openFileNeed]],
            ])('does not call files private when the %s live version opens them to everybody', (_case, liveNeeds) => {
                const sentences = getSentences(ownedFileNeed, liveNeeds);

                expect(sentences).toContain(openFilesSentence);
                expect(sentences).not.toContain(ownFilesSentence);
            });

            it('keeps the note when the version without an owner column reads no files', () => {
                expect(getSentences(ownedFileNeed, [{...openFileNeed, columns: {}}, ownedFileNeed])).toContain(
                    ownFilesSentence
                );
            });
        });

        it('keeps the texts of the confirmed need for an app ByteChef runs', () => {
            expect(getSentences(openNeed, [{...openNeed, writableColumns: []}], 'BYTECHEF')).toEqual([
                shownSentence,
                ownedSearchSentence,
            ]);
        });

        it('leaves out a moved link of the live version too', () => {
            hoisted.confirmedNeeds = [{...hoisted.confirmedNeeds[0], movedLinkColumns: ['customer']}];

            expect(getSentences(openNeed, [ownedNeed])).toEqual([
                signInSentence,
                expect.stringMatching(/^The column 'customer' no longer links to the table/),
                expect.stringMatching(/until you confirm it again/),
            ]);
        });
    });

    it.each([
        [true, /cannot use the table until you confirm it again/],
        [false, /someone who may manage apps in Production confirms it again: a workspace admin there/],
    ])('names a moved link and who confirms it again (manager: %s)', (canManage, confirmAgainText) => {
        const link = {columns: {name: 'STRING'}, labelColumn: 'name', tableName: 'customers'};

        hoisted.confirmedNeeds = [
            {
                ...hoisted.confirmedNeeds[0],
                movedLinkColumns: ['supplier'],
                need: {
                    columns: {customer: 'LINK', supplier: 'LINK'},
                    links: {customer: link, supplier: {...link, tableName: 'suppliers'}},
                    operations: ['READ'],
                    tableName: 'stock',
                    writableColumns: [],
                },
            },
        ];

        renderPanel({canManage});

        const stockItem = within(screen.getByRole('listitem', {name: 'table stock'}));

        expect(stockItem.getByText(/^The column 'supplier' no longer links to the table/)).toBeInTheDocument();
        expect(stockItem.getByText(confirmAgainText)).toBeInTheDocument();
        expect(stockItem.getByText(/of its entry in 'customers'/)).toBeInTheDocument();
        expect(stockItem.queryByText(/of its entry in 'suppliers'/)).not.toBeInTheDocument();
    });

    it('warns that withdrawing a need the live version uses makes its calls fail at once', async () => {
        renderPanel();

        const stockItem = within(screen.getByRole('region', {name: 'Confirmed needs'})).getByRole('listitem', {
            name: 'table stock',
        });

        await userEvent.click(within(stockItem).getByRole('button', {name: 'Withdraw'}));

        expect(
            screen.getByText(/The live version uses it, so its calls that need it fail at once\./)
        ).toBeInTheDocument();
    });

    it('leaves out every change without APP_MANAGE and the switch without APP_DEPLOY', () => {
        renderPanel({canDeploy: false, canManage: false});

        expect(screen.queryByRole('button', {name: 'Withdraw'})).not.toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Rotate key'})).not.toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Share'})).not.toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Configure'})).not.toBeInTheDocument();
        expect(screen.getByRole('switch', {name: 'Enable app Customer portal'})).toBeDisabled();
        expect(screen.getByTestId('app-releases-list')).toHaveTextContent('13 cannot deploy');
    });

    it('keeps the switch of an app that is off disabled while it needs setup, like its row does', () => {
        hoisted.missingNeeds = [
            {key: 'stock', kind: 'TABLE', label: 'table stock', need: {tableName: 'stock'}, needHash: 'hash-stock'},
        ];

        renderPanel({appInstance: {...(standaloneInstance as object), enabled: false} as never, projectVersion: 7});

        expect(screen.getByRole('switch', {name: 'Enable app Customer portal'})).toBeDisabled();
    });

    it('names the filling only from lists the user may view', () => {
        hoisted.listScopes = {...hoisted.listScopes, tables: false};

        renderPanel();

        const stockItem = screen.getByRole('listitem', {name: 'table stock'});

        expect(within(stockItem).queryByText(/Filled with stock/)).not.toBeInTheDocument();
        expect(within(stockItem).getByText('Filled')).toBeInTheDocument();
        expect(vi.mocked(useDataTablesQuery)).toHaveBeenCalledWith(
            expect.anything(),
            expect.objectContaining({enabled: false})
        );
    });

    it('deletes an app the version of its deployment no longer has', async () => {
        renderPanel({appInstance: {...(standaloneInstance as object), enabled: false, inVersion: false} as never});

        await userEvent.click(screen.getByRole('button', {name: 'Delete'}));
        await userEvent.click(screen.getByRole('button', {name: 'Delete app'}));

        expect(deleteDormantMutation.mutate).toHaveBeenCalledWith({appInstanceId: '13'});
    });
});
