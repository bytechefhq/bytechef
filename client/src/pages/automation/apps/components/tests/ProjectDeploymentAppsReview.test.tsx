import {Workflow} from '@/shared/middleware/automation/configuration';
import {render, screen, userEvent, waitFor, within} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import ProjectDeploymentAppsReview from '../ProjectDeploymentAppsReview';

const hoisted = vi.hoisted(() => ({
    appInstances: [] as Record<string, unknown>[],
    appVersions: {} as Record<string, number[]>,
    confirmedAgents: [] as Record<string, unknown>[],
    failing: [] as string[],
    loading: [] as string[],
    loadingMissingNeedsVersions: [] as number[],
    missingNeeds: {} as Record<
        string,
        Array<{
            key: string;
            kind: string;
            label: string;
            linkColumn: string | null;
            need: object;
            needHash: string;
        }>
    >,
    neededAgents: [] as Record<string, unknown>[],
    neededTables: [] as Record<string, unknown>[],
    neededTablesByVersion: {} as Record<number, Record<string, unknown>[]>,
    neededWorkflows: [] as {projectUuid: string; workflowUuid: string}[],
    versionWorkflows: {} as Record<number, unknown[]>,
}));

const missingNeed = (kind: string, key: string) => ({
    key,
    kind: kind.toUpperCase(),
    label: `${kind} ${key}`,
    linkColumn: null,
    need: {},
    needHash: `hash-${key}`,
});

vi.mock('@/pages/automation/apps/hooks/useProjectDeploymentApps', () => ({
    default: () => ({
        appInstances: hoisted.appInstances,
        appsEnabled: true,
        canDeploy: true,
        canManage: true,
        error: hoisted.failing.includes('apps') ? new Error('unavailable') : null,
        isLoading: false,
    }),
}));

vi.mock('@/pages/automation/apps/hooks/useAppWorkflowNames', () => ({
    default: () => ({
        workflowItems: [],
        workflowLabel: ({workflowUuid}: {workflowUuid: string}) => `Billing / ${workflowUuid}`,
    }),
}));

vi.mock('@/shared/queries/automation/projectWorkflows.queries', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/queries/automation/projectWorkflows.queries')),
    useGetProjectVersionWorkflowsQuery: vi.fn(
        (_projectId: number, projectVersion: number, _includeAllFields: boolean, enabled?: boolean) => {
            const failing = hoisted.failing.includes('workflows');

            return {
                data: enabled === false || failing ? undefined : (hoisted.versionWorkflows[projectVersion] ?? []),
                isError: failing,
            };
        }
    ),
}));

vi.mock('@/shared/middleware/graphql', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql')),
    useAppConfirmedNeedsQuery: vi.fn((variables: {appInstanceId: string}, options: {enabled?: boolean}) => ({
        data:
            options?.enabled === false || hoisted.failing.includes('needs') || hoisted.loading.includes('needs')
                ? undefined
                : {
                      appConfirmedNeeds: {
                          appInstanceId: variables.appInstanceId,
                          needs: [
                              {
                                  fillingId: null,
                                  key: 'approve',
                                  kind: 'WORKFLOW',
                                  need: {projectUuid: 'project-3', workflowUuid: 'approve-workflow'},
                                  needHash: 'hash-approve',
                                  usedByLiveVersion: true,
                              },
                              {
                                  fillingId: null,
                                  key: 'archive',
                                  kind: 'WORKFLOW',
                                  need: {projectUuid: 'project-3', workflowUuid: 'archive-workflow'},
                                  needHash: 'hash-archive',
                                  usedByLiveVersion: false,
                              },
                              ...hoisted.confirmedAgents,
                          ],
                      },
                  },
        isError: hoisted.failing.includes('needs'),
    })),
    useAppMissingNeedsQuery: vi.fn(
        (variables: {appInstanceId: string; projectVersion: number}, options: {enabled?: boolean}) => ({
            data:
                options?.enabled === false || hoisted.loadingMissingNeedsVersions.includes(variables.projectVersion)
                    ? undefined
                    : {appMissingNeeds: hoisted.missingNeeds[variables.appInstanceId] ?? []},
            isError: false,
        })
    ),
    useAppVersionsQuery: vi.fn((variables: {appId: string}) => ({
        data:
            hoisted.failing.includes('versions') || hoisted.loading.includes('versions')
                ? undefined
                : {
                      appVersions: (hoisted.appVersions[variables.appId] ?? []).map((projectVersion) => ({
                          appId: variables.appId,
                          gitCommitSha: null,
                          gitRef: null,
                          id: `${variables.appId}-${projectVersion}`,
                          neededAgents: hoisted.neededAgents,
                          neededTables: hoisted.neededTablesByVersion[projectVersion] ?? hoisted.neededTables,
                          neededWorkflows: hoisted.neededWorkflows,
                          projectVersion,
                      })),
                  },
        isError: hoisted.failing.includes('versions'),
    })),
}));

vi.mock('@/pages/automation/apps/components/AppNeedsConfirmDialog', () => ({
    default: ({missingNeeds, projectVersion}: {missingNeeds: Array<{label: string}>; projectVersion: number}) => (
        <div data-testid="app-needs-confirm-dialog">{`${projectVersion}: ${missingNeeds.map((missingNeed) => missingNeed.label).join(', ')}`}</div>
    ),
}));

const {useAppMissingNeedsQuery} = await import('@/shared/middleware/graphql');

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

const callableWorkflow = (workflowUuid: string, inputSchema?: string): Workflow => ({
    id: `${workflowUuid}-id`,
    triggers: [{name: 'trigger_1', parameters: {inputSchema}, type: 'workflow/v1/newWorkflowCall'}],
    workflowUuid,
});

const VERSION_WORKFLOWS = [callableWorkflow('archive-workflow'), callableWorkflow('other-workflow')];

const createReview = (
    onBlockedChange = vi.fn(),
    newProjectVersion = 8,
    workflows = VERSION_WORKFLOWS,
    disabledWorkflowUuids: string[] = []
) => (
    <ProjectDeploymentAppsReview
        disabledWorkflowUuids={disabledWorkflowUuids}
        newProjectVersion={newProjectVersion}
        onBlockedChange={onBlockedChange}
        projectDeployment={{environmentId: 2, id: 50, name: 'Billing Production', projectId: 3, projectVersion: 7}}
        projectUuid="project-3"
        workflows={workflows}
    />
);

const renderReview = (...parameters: Parameters<typeof createReview>) => render(createReview(...parameters));

describe('ProjectDeploymentAppsReview', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        hoisted.appInstances = [
            appInstance({app: {id: '1', name: 'Invoice approvals', status: 'ACTIVE'}, id: '11'}),
            appInstance({
                app: {id: '2', name: 'Customer portal', status: 'ACTIVE'},
                deploymentConnectionId: '5',
                hostingTarget: 'VERCEL',
                id: '13',
            }),
            appInstance({app: {id: '3', name: 'Stock overview', status: 'ACTIVE'}, enabled: false, id: '12'}),
        ];
        hoisted.appVersions = {'1': [6, 7], '2': [7, 8], '3': [7, 8]};
        hoisted.confirmedAgents = [];
        hoisted.failing = [];
        hoisted.loading = [];
        hoisted.neededAgents = [];
        hoisted.loadingMissingNeedsVersions = [];
        hoisted.neededTables = [];
        hoisted.neededTablesByVersion = {};
        hoisted.neededWorkflows = [];
        hoisted.versionWorkflows = {};
        hoisted.missingNeeds = {
            '12': [missingNeed('table', 'stock')],
            '13': [missingNeed('table', 'stock'), missingNeed('workflow', 'notify')],
        };
    });

    it('names the apps the version removes and the workflows the online screen calls that it drops', () => {
        renderReview();

        expect(
            screen.getByText(
                'Version V8 does not have Invoice approvals, so it goes offline in this deployment. Its URL, key, sign-in, sharing and confirmed needs are kept for a later version that has it.'
            )
        ).toBeInTheDocument();
        expect(
            screen.getByText(
                'The screen of Customer portal that is online still calls Billing / approve-workflow, which version V8 drops. Those calls fail until a release of the app that no longer calls it is online.'
            )
        ).toBeInTheDocument();
        expect(screen.queryByText(/archive-workflow/)).not.toBeInTheDocument();
    });

    it('shows the needs a switched-on app has not confirmed first, and keeps the deploy blocked until they are', async () => {
        const onBlockedChange = vi.fn();

        renderReview(onBlockedChange);

        const needs = screen.getByRole('listitem', {name: 'Customer portal'});

        expect(
            within(needs).getByText(
                'Customer portal needs what nobody confirmed in Production yet: table "stock", workflow "notify"'
            )
        ).toBeInTheDocument();
        expect(screen.queryByText(/Stock overview/)).not.toBeInTheDocument();
        expect(vi.mocked(useAppMissingNeedsQuery)).not.toHaveBeenCalledWith(
            {appInstanceId: '12', projectVersion: 8},
            expect.objectContaining({enabled: true})
        );

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(true));

        await userEvent.click(within(needs).getByRole('button', {name: 'Confirm needs'}));

        expect(screen.getByTestId('app-needs-confirm-dialog')).toHaveTextContent('8: table stock, workflow notify');
    });

    it('says what the links of an unconfirmed table open and that a link moved', () => {
        hoisted.missingNeeds['13'] = [
            {
                ...missingNeed('table', 'stock'),
                linkColumn: 'customer',
                need: {
                    columns: {customer: 'LINK'},
                    links: {customer: {columns: {name: 'STRING'}, labelColumn: 'name', tableName: 'customers'}},
                    operations: ['READ', 'CREATE'],
                    tableName: 'stock',
                    writableColumns: ['customer'],
                },
            },
        ];

        renderReview();

        const links = screen.getByRole('list', {name: 'What the links of table "stock" open'});

        expect(
            within(links)
                .getAllByRole('listitem')
                .map((item) => item.textContent)
        ).toEqual([
            "The column 'customer' no longer links to the table it was confirmed for. If it links to a table with another name, or to none, change the app first.",
            "With each row, the app also shows name of its entry in 'customers' (column 'customer').",
            "Whoever the app lets in can search and see every entry in 'customers' (name), to choose one.",
        ]);
    });

    describe('for an unconfirmed table', () => {
        const visitorSentence = 'Whoever the app lets in can see, change and delete these rows.';

        const signInSentence = 'This table needs sign-in, which is switched off for this app.';

        const useMissingTable = (hostingTarget: string, need: Record<string, unknown>, userAuthMode = 'NONE') => {
            hoisted.appInstances = [
                appInstance({
                    app: {id: '2', name: 'Customer portal', status: 'ACTIVE'},
                    hostingTarget,
                    id: '13',
                    userAuthMode,
                }),
            ];
            hoisted.missingNeeds['13'] = [
                {
                    ...missingNeed('table', 'stock'),
                    need: {columns: {}, operations: ['DELETE', 'READ', 'UPDATE'], tableName: 'stock', ...need},
                },
            ];
        };

        it('says who reaches its rows before the button that confirms', () => {
            useMissingTable('SELF_HOSTED', {});

            renderReview();

            const text = within(screen.getByRole('list', {name: 'Who reaches the rows of table "stock"'})).getByText(
                visitorSentence
            );

            expect(text.parentElement).toHaveClass('text-content-warning-primary');
            expect(text.compareDocumentPosition(screen.getByRole('button', {name: 'Confirm needs'}))).toBe(
                Node.DOCUMENT_POSITION_FOLLOWING
            );
            expect(screen.queryByText(signInSentence)).not.toBeInTheDocument();
        });

        it('goes by the need of the version, which added an owner column, and by the sign-in', () => {
            useMissingTable('SELF_HOSTED', {ownerColumn: 'owner_id'});

            const {unmount} = renderReview();

            expect(screen.getByText(signInSentence)).toBeInTheDocument();
            expect(screen.queryByText(/Whoever the app lets in/)).not.toBeInTheDocument();

            unmount();

            useMissingTable('SELF_HOSTED', {ownerColumn: 'owner_id'}, 'REQUIRED');

            renderReview();

            expect(screen.queryByText(signInSentence)).not.toBeInTheDocument();
        });

        it('names each table above what it says about it', () => {
            useMissingTable('SELF_HOSTED', {});

            hoisted.missingNeeds['13'].push({
                ...missingNeed('table', 'notes'),
                need: {columns: {}, operations: ['READ'], ownerColumn: 'owner_id', tableName: 'notes'},
            });

            renderReview();

            expect(screen.getByText('table "stock"').nextElementSibling).toHaveTextContent(visitorSentence);
            expect(screen.getByText('table "notes"').nextElementSibling).toHaveTextContent(signInSentence);
        });

        it('says nothing about visitors or sign-in for an app ByteChef runs', () => {
            useMissingTable('BYTECHEF', {serverSetValues: {created_by: {type: 'CALLER_ID'}}});

            renderReview();

            expect(screen.getByRole('button', {name: 'Confirm needs'})).toBeInTheDocument();
            expect(screen.queryByText('table "stock"')).not.toBeInTheDocument();
            expect(screen.queryByText(/Whoever the app lets in/)).not.toBeInTheDocument();
            expect(screen.queryByText(signInSentence)).not.toBeInTheDocument();
        });

        it('says who can open and add files for an app ByteChef runs', () => {
            useMissingTable('BYTECHEF', {
                columns: {photo: 'FILE'},
                operations: ['CREATE', 'READ'],
                writableColumns: ['photo'],
            });

            renderReview();

            const texts = within(screen.getByRole('list', {name: 'Who reaches the rows of table "stock"'}));

            expect(texts.getAllByRole('listitem').map((item) => item.textContent)).toEqual([
                'Everyone who can see a row can also open its file.',
                "People can add a file to 'photo'. Files are not checked for viruses.",
            ]);
        });
    });

    describe('for a table that is confirmed', () => {
        const signInSentence = 'This table needs sign-in, which is switched off for this app.';

        const ownedTable = {callerIdColumns: [], key: 'stock', operations: ['READ'], ownerColumn: 'owner_id'};

        const useNeededTables = (neededTables: Record<string, unknown>[], overrides: Record<string, unknown> = {}) => {
            hoisted.appInstances = [
                appInstance({
                    app: {id: '2', name: 'Customer portal', status: 'ACTIVE'},
                    hostingTarget: 'SELF_HOSTED',
                    id: '13',
                    ...overrides,
                }),
            ];
            hoisted.failing = [];
            hoisted.missingNeeds = {};
            hoisted.neededTables = neededTables;
        };

        const renderQuietReview = (onBlockedChange = vi.fn()) =>
            renderReview(onBlockedChange, 8, [...VERSION_WORKFLOWS, callableWorkflow('approve-workflow')]);

        it('appears for the missing sign-in alone and does not block the deploy', async () => {
            useNeededTables([
                ownedTable,
                {callerIdColumns: ['created_by'], key: 'notes', operations: ['READ'], ownerColumn: null},
                {callerIdColumns: [], key: 'open', operations: ['READ'], ownerColumn: null},
            ]);

            const onBlockedChange = vi.fn();

            renderQuietReview(onBlockedChange);

            expect(screen.getAllByText(signInSentence)).toHaveLength(2);
            expect(screen.getByText('table "stock"').nextElementSibling).toHaveTextContent(signInSentence);
            expect(screen.getByText('table "notes"').nextElementSibling).toHaveTextContent(signInSentence);
            expect(screen.queryByText('table "open"')).not.toBeInTheDocument();
            expect(screen.queryByRole('button', {name: 'Confirm needs'})).not.toBeInTheDocument();

            await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));
        });

        it.each([
            ['with sign-in', {userAuthMode: 'REQUIRED'}],
            ['that ByteChef runs', {hostingTarget: 'BYTECHEF'}],
            ['with sign-in that is switched off', {enabled: false, userAuthMode: 'REQUIRED'}],
        ])('does not appear for an app %s', (_label, overrides) => {
            useNeededTables([ownedTable], overrides);

            renderQuietReview();

            expect(screen.queryByText(signInSentence)).not.toBeInTheDocument();
            expect(screen.queryByRole('listitem', {name: 'Customer portal'})).not.toBeInTheDocument();
        });

        it('says of an app that is switched off that its calls will fail, and does not block the deploy', async () => {
            useNeededTables([ownedTable], {enabled: false});

            const onBlockedChange = vi.fn();

            renderQuietReview(onBlockedChange);

            expect(screen.getByText('table "stock"').nextElementSibling).toHaveTextContent(
                'This table needs sign-in, which is switched off for this app, so its calls will fail once the app is switched on.'
            );
            expect(screen.queryByText(signInSentence)).not.toBeInTheDocument();

            await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));
        });

        it('says it of a table whose key a missing connection has too', () => {
            useNeededTables([ownedTable]);

            hoisted.missingNeeds = {'13': [missingNeed('connection', 'stock')]};

            renderQuietReview();

            expect(screen.getAllByText(signInSentence)).toHaveLength(1);
        });

        it('says it once for a table that is not confirmed either', () => {
            useNeededTables([ownedTable]);

            hoisted.missingNeeds = {
                '13': [
                    {
                        ...missingNeed('table', 'stock'),
                        need: {columns: {}, operations: ['READ'], ownerColumn: 'owner_id', tableName: 'stock'},
                    },
                ],
            };

            renderQuietReview();

            expect(screen.getAllByText(signInSentence)).toHaveLength(1);
        });
    });

    describe('for a table that loses its owner column', () => {
        const openedText = (people: string, verbs = 'see, change and delete') =>
            `Version V8 no longer keeps these rows apart by person. ${people} can then ${verbs} all rows, also those people saved as their own.`;

        const toTable = (ownerColumn: string | null, overrides: Record<string, unknown> = {}) => ({
            callerIdColumns: [],
            key: 'notes',
            operations: ['READ', 'CREATE', 'UPDATE', 'DELETE'],
            ownerColumn,
            ...overrides,
        });

        const useVersions = (
            neededTablesByVersion: Record<number, Record<string, unknown>[]>,
            overrides: Record<string, unknown> = {}
        ) => {
            hoisted.appInstances = [
                appInstance({
                    app: {id: '2', name: 'Customer portal', status: 'ACTIVE'},
                    hostingTarget: 'SELF_HOSTED',
                    id: '13',
                    userAuthMode: 'OPTIONAL',
                    ...overrides,
                }),
            ];
            hoisted.appVersions = {'2': [5, 6, 7, 8]};
            hoisted.missingNeeds = {};
            hoisted.neededTablesByVersion = neededTablesByVersion;
        };

        const renderQuietReview = (onBlockedChange = vi.fn()) =>
            renderReview(onBlockedChange, 8, [...VERSION_WORKFLOWS, callableWorkflow('approve-workflow')]);

        const getTexts = () =>
            within(screen.getByRole('list', {name: 'Who reaches the rows of table "notes"'}))
                .getAllByRole('listitem')
                .map((item) => item.textContent);

        it.each([
            ['NONE', 'Whoever the app lets in'],
            ['OPTIONAL', 'Whoever the app lets in'],
            ['REQUIRED', 'Everyone who can sign in to the app'],
        ])('says who then reaches the rows with sign-in %s, without blocking', async (userAuthMode, people) => {
            useVersions({7: [toTable('owner_id')], 8: [toTable(null)]}, {userAuthMode});

            const onBlockedChange = vi.fn();

            renderQuietReview(onBlockedChange);

            expect(screen.getByText('table "notes"')).toBeInTheDocument();
            expect(getTexts()).toEqual([openedText(people)]);

            await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));
        });

        it('says it of an app ByteChef runs', () => {
            useVersions(
                {7: [toTable('owner_id')], 8: [toTable(null, {operations: ['READ']})]},
                {hostingTarget: 'BYTECHEF', userAuthMode: 'REQUIRED'}
            );

            renderQuietReview();

            expect(getTexts()).toEqual([openedText('Everyone who can use the app', 'see')]);
        });

        it('says it of an app that is switched off', () => {
            useVersions({7: [toTable('owner_id')], 8: [toTable(null, {operations: ['UPDATE']})]}, {enabled: false});

            renderQuietReview();

            expect(getTexts()).toEqual([
                'Version V8 no longer keeps these rows apart by person. Whoever the app lets in can, once the app is switched on, change all rows, also those people saved as their own.',
            ]);
        });

        it('says that signing in is needed when the version stores the person in another column', () => {
            useVersions({7: [toTable('owner_id')], 8: [toTable(null, {callerIdColumns: ['created_by']})]});

            renderQuietReview();

            expect(getTexts()).toEqual([openedText('Everyone who can sign in to the app')]);
        });

        it('compares with the release that is online and the one that is building', () => {
            const connected = {
                currentDeployment: {appVersion: {projectVersion: 5}, status: 'READY'},
                deploymentConnectionId: '5',
                deployments: [{appVersion: {projectVersion: 6}, status: 'BUILDING'}],
                hostingTarget: 'VERCEL',
            };

            useVersions(
                {5: [toTable('owner_id')], 6: [toTable(null)], 7: [toTable(null)], 8: [toTable(null)]},
                connected
            );

            const {unmount} = renderQuietReview();

            expect(getTexts()).toHaveLength(1);

            unmount();

            useVersions(
                {5: [toTable(null)], 6: [toTable('owner_id')], 7: [toTable(null)], 8: [toTable(null)]},
                connected
            );

            const {unmount: unmountBuilding} = renderQuietReview();

            expect(getTexts()).toHaveLength(1);

            unmountBuilding();

            useVersions(
                {5: [toTable(null)], 6: [toTable(null)], 7: [toTable('owner_id')], 8: [toTable(null)]},
                connected
            );

            renderQuietReview();

            expect(screen.queryByText(/apart by person/)).not.toBeInTheDocument();
        });

        it('ignores a recorded release of an app without a deployment connection', () => {
            useVersions(
                {5: [toTable('owner_id')], 7: [toTable(null)], 8: [toTable(null)]},
                {currentDeployment: {appVersion: {projectVersion: 5}, status: 'READY'}}
            );

            renderQuietReview();

            expect(screen.queryByText(/apart by person/)).not.toBeInTheDocument();
        });

        it.each([
            ['the version keeps the owner column', {7: [toTable('owner_id')], 8: [toTable('user_id')]}],
            ['no live version has one', {6: [toTable('owner_id')], 7: [toTable(null)], 8: [toTable(null)]}],
            ['another table had it', {7: [toTable('owner_id', {key: 'stock'})], 8: [toTable(null)]}],
            ['the version only adds rows', {7: [toTable('owner_id')], 8: [toTable(null, {operations: ['CREATE']})]}],
            ['the version drops the table', {7: [toTable('owner_id')], 8: []}],
        ])('says nothing when %s', (_label, neededTablesByVersion) => {
            useVersions(neededTablesByVersion);

            renderQuietReview();

            expect(screen.queryByText(/apart by person/)).not.toBeInTheDocument();
        });

        it('says it above what an unconfirmed table opens, under one heading', () => {
            useVersions({7: [toTable('owner_id')], 8: [toTable(null, {operations: ['READ']})]});

            hoisted.missingNeeds = {
                '13': [
                    {
                        ...missingNeed('table', 'notes'),
                        need: {columns: {}, operations: ['READ'], tableName: 'notes'},
                    },
                    missingNeed('connection', 'notes'),
                ],
            };

            renderQuietReview();

            expect(screen.getAllByText('table "notes"')).toHaveLength(1);
            expect(getTexts()).toEqual([
                openedText('Whoever the app lets in', 'see'),
                'Whoever the app lets in can see these rows.',
            ]);
            expect(screen.getAllByText(/apart by person/)).toHaveLength(1);
        });
    });

    it('does not block the deploy when every switched-on app has what the version needs', async () => {
        hoisted.missingNeeds = {};

        const onBlockedChange = vi.fn();

        renderReview(onBlockedChange);

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

        expect(screen.queryByRole('button', {name: 'Confirm needs'})).not.toBeInTheDocument();
    });

    it('keeps the deploy blocked while it still checks what a switched-on app needs', async () => {
        hoisted.missingNeeds = {};
        hoisted.loadingMissingNeedsVersions = [8];

        const onBlockedChange = vi.fn();

        renderReview(onBlockedChange);

        await waitFor(() => expect(onBlockedChange).toHaveBeenCalledWith(true));

        expect(onBlockedChange).not.toHaveBeenCalledWith(false);
    });

    it.each([true, false])(
        'keeps the deploy blocked until the versions of an app are loaded, switched on: %s',
        async (enabled) => {
            hoisted.appInstances = [appInstance({enabled})];
            hoisted.appVersions = {'2': [7, 8]};
            hoisted.loading = ['versions'];
            hoisted.missingNeeds = {};

            const onBlockedChange = vi.fn();

            const {rerender} = renderReview(onBlockedChange);

            await waitFor(() => expect(onBlockedChange).toHaveBeenCalledWith(true));

            expect(onBlockedChange).not.toHaveBeenCalledWith(false);

            hoisted.loading = [];

            rerender(createReview(onBlockedChange));

            await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));
        }
    );

    it('says that a switched-off app could not be checked and does not block the deploy for good', async () => {
        hoisted.appInstances = [appInstance({enabled: false})];
        hoisted.failing = ['versions'];

        const onBlockedChange = vi.fn();

        renderReview(onBlockedChange);

        expect(screen.getByText(/ could not be checked\.$/)).toBeInTheDocument();

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));
    });

    it('does not let the result for another version unblock the deploy', async () => {
        hoisted.missingNeeds = {};
        hoisted.appVersions = {'1': [7, 8, 9], '2': [7, 8, 9], '3': [7, 8, 9]};

        const onBlockedChange = vi.fn();

        const {rerender} = renderReview(onBlockedChange);

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

        hoisted.loadingMissingNeedsVersions = [9];

        rerender(
            <ProjectDeploymentAppsReview
                disabledWorkflowUuids={[]}
                newProjectVersion={9}
                onBlockedChange={onBlockedChange}
                projectDeployment={{
                    environmentId: 2,
                    id: 50,
                    name: 'Billing Production',
                    projectId: 3,
                    projectVersion: 7,
                }}
                projectUuid="project-3"
                workflows={VERSION_WORKFLOWS}
            />
        );

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(true));
    });

    it('warns when the version changes the input schema of a workflow the online screen calls', async () => {
        hoisted.missingNeeds = {};
        hoisted.versionWorkflows = {7: [callableWorkflow('approve-workflow', '{"type":"object","properties":{}}')]};

        const onBlockedChange = vi.fn();

        renderReview(onBlockedChange, 8, [
            callableWorkflow('approve-workflow', '{"type":"object","properties":{"note":{"type":"string"}}}'),
        ]);

        expect(
            screen.getByText(
                'The screen of Customer portal that is online still calls Billing / approve-workflow, whose input schema version V8 changes. Those calls can fail until a release of the app for version V8 is online.'
            )
        ).toBeInTheDocument();

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));
    });

    it('does not warn about an input schema that is only written differently', () => {
        hoisted.missingNeeds = {};
        hoisted.versionWorkflows = {7: [callableWorkflow('approve-workflow', '{"type":"object","properties":{}}')]};

        renderReview(vi.fn(), 8, [callableWorkflow('approve-workflow', '{ "properties": {}, "type": "object" }')]);

        expect(screen.queryByText(/input schema/)).not.toBeInTheDocument();
    });

    it('compares the input schema with the version of the release that is online', () => {
        hoisted.missingNeeds = {};
        hoisted.appInstances = [
            appInstance({
                app: {id: '2', name: 'Customer portal', status: 'ACTIVE'},
                currentDeployment: {appVersion: {projectVersion: 6}},
                hostingTarget: 'VERCEL',
                id: '13',
            }),
        ];
        hoisted.versionWorkflows = {
            6: [callableWorkflow('approve-workflow')],
            7: [callableWorkflow('approve-workflow', '{"type":"object"}')],
        };

        renderReview(vi.fn(), 8, [callableWorkflow('approve-workflow', '{"type":"object"}')]);

        expect(screen.getByText(/whose input schema version V8 changes/)).toBeInTheDocument();
    });

    describe('with an agent of the project', () => {
        const agent = {key: 'dunning', label: 'Dunning agent', projectUuid: 'project-3', workflowUuid: 'dunning-agent'};

        const confirmedAgent = {
            fillingId: null,
            key: 'dunning',
            kind: 'AGENT',
            need: {label: agent.label, projectUuid: agent.projectUuid, workflowUuid: agent.workflowUuid},
            needHash: 'hash-dunning',
            usedByLiveVersion: true,
        };

        it('warns that the version drops an agent the online screen uses', () => {
            hoisted.confirmedAgents = [confirmedAgent];

            renderReview(vi.fn(), 8, [callableWorkflow('approve-workflow')]);

            expect(
                screen.getByText(
                    'The screen of Customer portal that is online still calls Billing / dunning-agent, which version V8 drops. Those calls fail until a release of the app that no longer calls it is online.'
                )
            ).toBeInTheDocument();
        });

        it('does not compare the input schema of an agent', () => {
            hoisted.confirmedAgents = [confirmedAgent];
            hoisted.versionWorkflows = {
                6: [callableWorkflow('approve-workflow'), callableWorkflow('dunning-agent')],
                7: [callableWorkflow('approve-workflow'), callableWorkflow('dunning-agent')],
            };

            renderReview(vi.fn(), 8, [
                callableWorkflow('approve-workflow'),
                callableWorkflow('dunning-agent', '{"type":"object"}'),
            ]);

            expect(screen.queryByText(/whose input schema version V8 changes/)).not.toBeInTheDocument();
            expect(screen.queryByText(/which version V8 drops/)).not.toBeInTheDocument();
        });

        it('warns that an agent the version needs is switched off', () => {
            hoisted.neededAgents = [agent];

            renderReview(vi.fn(), 8, [callableWorkflow('approve-workflow')], ['dunning-agent']);

            expect(
                screen.getByText(
                    'Customer portal needs Billing / dunning-agent, which is switched off. Its calls fail until the agent is switched on.'
                )
            ).toBeInTheDocument();
        });
    });

    it('warns, without blocking, when a workflow of the project that a switched-on app needs is switched off', async () => {
        hoisted.missingNeeds = {};
        hoisted.neededWorkflows = [
            {projectUuid: 'project-3', workflowUuid: 'archive-workflow'},
            {projectUuid: 'project-3', workflowUuid: 'other-workflow'},
            {projectUuid: 'project-4', workflowUuid: 'foreign-workflow'},
        ];

        const onBlockedChange = vi.fn();

        renderReview(onBlockedChange, 8, VERSION_WORKFLOWS, ['other-workflow', 'foreign-workflow']);

        expect(
            screen.getByText(
                'Customer portal needs Billing / other-workflow, which is switched off. Its calls fail until the workflow is switched on.'
            )
        ).toBeInTheDocument();
        expect(screen.queryByText(/Stock overview/)).not.toBeInTheDocument();

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));
    });

    it.each(['needs', 'versions', 'workflows'])(
        'says an app could not be checked when its %s fail to load',
        (failing) => {
            hoisted.failing = [failing];
            hoisted.missingNeeds = {};

            renderReview(vi.fn(), 8, [callableWorkflow('approve-workflow')]);

            expect(
                within(screen.getByRole('listitem', {name: 'Customer portal'})).getByText(
                    'Customer portal could not be checked.'
                )
            ).toBeInTheDocument();
        }
    );

    it('says the apps could not be checked when they fail to load', () => {
        hoisted.appInstances = [];
        hoisted.failing = ['apps'];

        renderReview();

        expect(
            within(screen.getByRole('region', {name: 'Apps'})).getByText('The apps could not be checked.')
        ).toBeInTheDocument();
    });

    it('keeps the deploy blocked while it still loads what the online screen calls', async () => {
        hoisted.loading = ['needs'];
        hoisted.missingNeeds = {};

        const onBlockedChange = vi.fn();

        renderReview(onBlockedChange);

        await waitFor(() => expect(onBlockedChange).toHaveBeenCalledWith(true));

        expect(onBlockedChange).not.toHaveBeenCalledWith(false);
    });
});
