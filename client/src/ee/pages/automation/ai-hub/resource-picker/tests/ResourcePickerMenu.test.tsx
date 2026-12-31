import {AUTHORITIES} from '@/shared/constants';
import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {render, screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import type {UseQueryResult} from '@tanstack/react-query';

const mockQuerySuccess = <T,>(data: T, isLoading = false): UseQueryResult<T, Error> =>
    ({
        data,
        error: null,
        isError: false,
        isLoading,
        isPending: isLoading,
        isSuccess: !isLoading,
        refetch: vi.fn(),
        status: isLoading ? 'pending' : 'success',
    }) as unknown as UseQueryResult<T, Error>;

vi.mock('@/shared/queries/automation/projects.queries', async (importOriginal) => ({
    ...(await importOriginal<object>()),
    useGetWorkspaceProjectsQuery: vi.fn(),
}));

vi.mock('@/shared/queries/automation/projectWorkflows.queries', () => ({
    useGetProjectWorkflowsQuery: vi.fn(),
}));

const resourceQueries = vi.hoisted(() => ({
    useA2aServersQuery: vi.fn(),
    useApiConnectorsQuery: vi.fn(),
    useComponentRulesQuery: vi.fn(),
    useCustomComponentsQuery: vi.fn(),
    useDataSyncsQuery: vi.fn(),
    useDataTablesQuery: vi.fn(),
    useGetApiCollectionsQuery: vi.fn(),
    useGetAssetFilesQuery: vi.fn(),
    useGetWorkspaceProjectDeploymentsQuery: vi.fn(),
    useGetWorkspaceProjectWorkflowExecutionsInfiniteQuery: vi.fn(),
    useKnowledgeBasesQuery: vi.fn(),
    useWorkspaceMcpServersQuery: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<object>()),
    useA2aServersQuery: resourceQueries.useA2aServersQuery,
    useAiAgentsQuery: vi.fn(),
    useApiConnectorsQuery: resourceQueries.useApiConnectorsQuery,
    useComponentRulesQuery: resourceQueries.useComponentRulesQuery,
    useCustomComponentsQuery: resourceQueries.useCustomComponentsQuery,
    useDataSyncsQuery: resourceQueries.useDataSyncsQuery,
    useDataTablesQuery: resourceQueries.useDataTablesQuery,
    useGetAssetFilesQuery: resourceQueries.useGetAssetFilesQuery,
    useKnowledgeBasesQuery: resourceQueries.useKnowledgeBasesQuery,
    useWorkspaceMcpServersQuery: resourceQueries.useWorkspaceMcpServersQuery,
}));

vi.mock('@/ee/shared/mutations/automation/apiCollections.queries', () => ({
    ApiCollectionKeys: {apiCollections: ['apiCollections']},
    useGetApiCollectionsQuery: resourceQueries.useGetApiCollectionsQuery,
}));

vi.mock('@/shared/queries/automation/projectDeployments.queries', () => ({
    ProjectDeploymentKeys: {projectDeployments: ['projectDeployments']},
    useGetWorkspaceProjectDeploymentsQuery: resourceQueries.useGetWorkspaceProjectDeploymentsQuery,
}));

vi.mock('@/shared/queries/automation/workflowExecutions.queries', () => ({
    WorkflowExecutionKeys: {workflowExecutions: ['automation_workflowExecutions']},
    useGetWorkspaceProjectWorkflowExecutionsInfiniteQuery:
        resourceQueries.useGetWorkspaceProjectWorkflowExecutionsInfiniteQuery,
}));

const environment = vi.hoisted(() => ({currentEnvironmentId: 0}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: (selector: (state: {currentEnvironmentId: number}) => unknown) => selector(environment),
}));

vi.mock('use-debounce', () => ({
    useDebouncedCallback: (fn: (value: string) => void) => fn,
}));

const {useGetWorkspaceProjectsQuery} = await import('@/shared/queries/automation/projects.queries');
const {useGetProjectWorkflowsQuery} = await import('@/shared/queries/automation/projectWorkflows.queries');

const {useAiAgentsQuery} = await import('@/shared/middleware/graphql');

const mockUseAiAgentsQuery = vi.mocked(useAiAgentsQuery);
const mockUseGetWorkspaceProjectsQuery = vi.mocked(useGetWorkspaceProjectsQuery);
const mockUseGetProjectWorkflowsQuery = vi.mocked(useGetProjectWorkflowsQuery);

const AI_AGENTS = [
    {id: '42', title: 'Support Agent'},
    {id: '43', title: 'Sales Agent'},
];

const PROJECTS = [
    {id: 10, name: 'Alpha Project', projectWorkflowIds: [101], workspaceId: 1},
    {id: 20, name: 'Beta Project', projectWorkflowIds: [201, 202], workspaceId: 1},
    {id: 30, name: 'Empty Project', projectWorkflowIds: [], workspaceId: 1},
    {codeWorkflow: true, codeWorkflowLanguage: 'JAVASCRIPT', id: 40, name: 'Scripted', workspaceId: 1},
];

const WORKFLOWS_BY_PROJECT: Record<number, Array<{id: string; label: string; projectWorkflowId: number}>> = {
    10: [{id: 'wf-alpha-onboarding', label: 'Alpha Onboarding', projectWorkflowId: 101}],
    20: [
        {id: 'wf-beta-checkout', label: 'Beta Checkout', projectWorkflowId: 201},
        {id: 'wf-beta-refund', label: 'Beta Refund', projectWorkflowId: 202},
    ],
};

const ADMIN_KIND_LABELS = ['Agent Rules', 'API Connectors', 'Code Workflows', 'Custom Components'];

const signIn = (authority: string) =>
    authenticationStore.setState({account: {authorities: [authority]} as never, authenticated: true});

const setupMocks = () => {
    resourceQueries.useApiConnectorsQuery.mockReturnValue(
        mockQuerySuccess({apiConnectors: [{id: '11', name: 'petstore', title: 'Petstore'}]})
    );
    resourceQueries.useComponentRulesQuery.mockReturnValue(
        mockQuerySuccess({
            componentRules: [
                {
                    componentName: 'slack',
                    componentTitle: 'Slack',
                    id: '12',
                    ruleAction: 'BLOCK',
                    toolName: 'sendMessage',
                },
            ],
        })
    );
    resourceQueries.useCustomComponentsQuery.mockReturnValue(
        mockQuerySuccess({customComponents: [{id: '13', name: 'weather', title: 'Weather'}]})
    );
    resourceQueries.useDataTablesQuery.mockReturnValue(
        mockQuerySuccess({dataTables: [{baseName: 'customers', id: '14'}]})
    );
    resourceQueries.useA2aServersQuery.mockReturnValue(
        mockQuerySuccess({
            a2aServers: [
                {environmentId: '2', id: '1', name: 'Orders A2A'},
                {environmentId: '0', id: '9', name: 'Development A2A'},
            ],
        })
    );
    resourceQueries.useDataSyncsQuery.mockReturnValue(
        mockQuerySuccess({dataSyncs: [{id: '10', title: 'Contacts Sync'}, null]})
    );
    resourceQueries.useGetApiCollectionsQuery.mockReturnValue(mockQuerySuccess([{id: 2, name: 'Orders API'}]));
    resourceQueries.useGetAssetFilesQuery.mockReturnValue(
        mockQuerySuccess({assetFiles: [{id: '3', name: 'report.md'}]})
    );
    resourceQueries.useGetWorkspaceProjectDeploymentsQuery.mockReturnValue(
        mockQuerySuccess([{id: 4, name: 'Orders Deployment'}])
    );
    resourceQueries.useGetWorkspaceProjectWorkflowExecutionsInfiniteQuery.mockReturnValue(
        mockQuerySuccess({
            pages: [
                {
                    content: [
                        {id: 5, job: {label: 'Sync Orders'}, workflow: {label: 'Sync Orders'}},
                        {id: 6, workflow: {label: 'Failed Trigger'}},
                    ],
                },
            ],
        })
    );
    resourceQueries.useKnowledgeBasesQuery.mockReturnValue(
        mockQuerySuccess({knowledgeBases: [{id: '7', name: 'Handbook'}]})
    );
    resourceQueries.useWorkspaceMcpServersQuery.mockReturnValue(
        mockQuerySuccess({
            workspaceMcpServers: [
                {environmentId: '2', id: '8', name: 'Orders MCP'},
                {environmentId: '0', id: '9', name: 'Development MCP'},
            ],
        })
    );
    mockUseAiAgentsQuery.mockReturnValue(mockQuerySuccess({aiAgents: AI_AGENTS}) as never);
    mockUseGetWorkspaceProjectsQuery.mockReturnValue(mockQuerySuccess(PROJECTS) as never);
    mockUseGetProjectWorkflowsQuery.mockImplementation(
        (projectId: number) => mockQuerySuccess(WORKFLOWS_BY_PROJECT[projectId]) as never
    );
};

const setEnabledFeatures = ({assetFile, knowledgeBase}: {assetFile: boolean; knowledgeBase: boolean}) =>
    applicationInfoStore.setState((state) => ({
        ai: {...state.ai, knowledgeBase: {enabled: knowledgeBase}},
        assetFile: {enabled: assetFile},
    }));

const renderMenu = async (extraProps?: Record<string, unknown>) => {
    const {default: ResourcePickerMenu} = await import('../ResourcePickerMenu');
    const onSelect = vi.fn();

    render(
        <ResourcePickerMenu
            onSelect={onSelect}
            trigger={<button>Open picker</button>}
            workspaceId={1}
            {...extraProps}
        />
    );

    return {onSelect};
};

const openMenu = async () => {
    await userEvent.click(screen.getByRole('button', {name: /open picker/i}));
};

const openEntry = async (...labels: string[]) => {
    for (const label of labels) {
        await userEvent.click(await screen.findByText(label));
    }
};

const getEntryLabels = () => screen.getAllByRole('option').map((option) => option.textContent);

const drillIntoProject = async (projectName: string) => {
    await userEvent.click(await screen.findByText('Workflows'));
    await userEvent.click(await screen.findByText(projectName));
};

describe('ResourcePickerMenu', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        environment.currentEnvironmentId = 0;

        setupMocks();
        setEnabledFeatures({assetFile: true, knowledgeBase: true});
        signIn(AUTHORITIES.ADMIN);
    });

    it('leaves out knowledge bases and files when they are turned off, in search too', async () => {
        setEnabledFeatures({assetFile: false, knowledgeBase: false});

        await renderMenu();
        await openMenu();

        expect(await screen.findByText('Data')).toBeInTheDocument();
        expect(screen.queryByText('Files')).not.toBeInTheDocument();

        await openEntry('Data');

        expect(getEntryLabels()).toEqual(['Back', 'Data Syncs', 'Data Tables']);

        await openEntry('Back');

        await userEvent.type(screen.getByPlaceholderText('Search resources…'), 'o');

        expect(await screen.findByText('Orders API')).toBeInTheDocument();
        expect(resourceQueries.useGetAssetFilesQuery).not.toHaveBeenCalledWith(expect.anything(), {enabled: true});
        expect(resourceQueries.useKnowledgeBasesQuery).not.toHaveBeenCalledWith(expect.anything(), {enabled: true});
    });

    it('groups the resources so that the root menu stays short', async () => {
        await renderMenu();
        await openMenu();

        expect(getEntryLabels()).toEqual([
            'Workflows',
            'AI Agents',
            'Projects',
            'Files',
            'Data',
            'APIs and Servers',
            'Customize',
            'Tools',
        ]);
    });

    it.each([
        ['APIs and Servers', ['A2A Servers', 'API Collections', 'API Connectors', 'MCP Servers']],
        ['Customize', ['Agent Rules', 'Custom Components']],
        ['Data', ['Data Syncs', 'Data Tables', 'Knowledge Bases']],
        ['Workflows', ['Code Workflows', 'Executions', 'Alpha Project1', 'Beta Project2']],
    ])('lists what is in the %s group', async (groupLabel, entryLabels) => {
        await renderMenu();
        await openMenu();
        await openEntry(groupLabel);

        expect(getEntryLabels()).toEqual(['Back', ...entryLabels]);
    });

    it('steps back from a resource to its group and then to the root menu', async () => {
        await renderMenu();
        await openMenu();
        await openEntry('Data', 'Knowledge Bases', 'Back');

        expect(getEntryLabels()).toEqual(['Back', 'Data Syncs', 'Data Tables', 'Knowledge Bases']);

        await openEntry('Back');

        expect(getEntryLabels()).toContain('Projects');
    });

    it('offers rules, connectors, code workflows and custom components to admins only', async () => {
        signIn(AUTHORITIES.USER);

        await renderMenu();
        await openMenu();

        expect(getEntryLabels()).toEqual([
            'Workflows',
            'AI Agents',
            'Projects',
            'Files',
            'Data',
            'APIs and Servers',
            'Tools',
        ]);

        for (const groupLabel of ['APIs and Servers', 'Workflows']) {
            await openEntry(groupLabel);

            for (const label of ADMIN_KIND_LABELS) {
                expect(screen.queryByText(label)).not.toBeInTheDocument();
            }

            await openEntry('Back');
        }

        await userEvent.type(screen.getByPlaceholderText('Search resources…'), 'e');

        expect(await screen.findByText('customers')).toBeInTheDocument();
        expect(screen.queryByText('Petstore')).not.toBeInTheDocument();
        expect(resourceQueries.useComponentRulesQuery).not.toHaveBeenCalledWith(expect.anything(), {enabled: true});
    });

    it.each([1, 2])(
        'offers deployments instead of projects and what is built in them in environment %s',
        async (environmentId) => {
            environment.currentEnvironmentId = environmentId;

            await renderMenu();
            await openMenu();

            expect(getEntryLabels()).toEqual([
                'Executions',
                'Deployments',
                'Files',
                'Data',
                'APIs and Servers',
                'Customize',
                'Tools',
            ]);

            await openEntry('Data');

            expect(getEntryLabels()).toEqual(['Back', 'Data Tables', 'Knowledge Bases']);

            await openEntry('Back');

            await userEvent.type(screen.getByPlaceholderText('Search resources…'), 'e');

            expect(await screen.findByText('Orders Deployment')).toBeInTheDocument();
            expect(screen.queryByText('Sales Agent')).not.toBeInTheDocument();
            expect(screen.queryByText('Contacts Sync')).not.toBeInTheDocument();
            expect(screen.queryByText('Alpha Project')).not.toBeInTheDocument();
            expect(screen.queryByText('Workflows (pick a project)')).not.toBeInTheDocument();
            expect(mockUseGetWorkspaceProjectsQuery).not.toHaveBeenCalledWith({id: 1}, true);
        }
    );

    it.each([
        [['APIs and Servers', 'A2A Servers'], 'Orders A2A', {id: '1', kind: 'a2aServer', name: 'Orders A2A'}],
        [['APIs and Servers', 'API Collections'], 'Orders API', {id: '2', kind: 'apiCollection', name: 'Orders API'}],
        [['APIs and Servers', 'API Connectors'], 'Petstore', {id: '11', kind: 'apiConnector', name: 'Petstore'}],
        [
            ['Customize', 'Agent Rules'],
            'Slack sendMessage',
            {id: '12', kind: 'componentRule', name: 'Slack sendMessage'},
        ],
        [
            ['Workflows', 'Code Workflows'],
            'Scripted',
            {id: '40', kind: 'codeWorkflow', language: 'JAVASCRIPT', name: 'Scripted'},
        ],
        [['Customize', 'Custom Components'], 'Weather', {id: '13', kind: 'customComponent', name: 'Weather'}],
        [['Data', 'Data Tables'], 'customers', {id: '14', kind: 'dataTable', name: 'customers'}],
        [['Data', 'Data Syncs'], 'Contacts Sync', {id: '10', kind: 'dataSync', name: 'Contacts Sync'}],
        [['Files'], 'report.md', {id: '3', kind: 'file', name: 'report.md'}],
        [['Deployments'], 'Orders Deployment', {id: '4', kind: 'projectDeployment', name: 'Orders Deployment'}],
        [['Workflows', 'Executions'], 'Sync Orders #5', {id: '5', kind: 'workflowExecution', name: 'Sync Orders #5'}],
        [['Data', 'Knowledge Bases'], 'Handbook', {id: '7', kind: 'knowledgeBase', name: 'Handbook'}],
        [['APIs and Servers', 'MCP Servers'], 'Orders MCP', {id: '8', kind: 'mcpServer', name: 'Orders MCP'}],
        [['Projects'], 'Empty Project', {id: '30', kind: 'project', name: 'Empty Project'}],
    ])('picks a resource from %j', async (entryLabels, resourceName, selection) => {
        environment.currentEnvironmentId = entryLabels.includes('Deployments') ? 2 : 0;

        resourceQueries.useA2aServersQuery.mockReturnValue(
            mockQuerySuccess({a2aServers: [{environmentId: '0', id: '1', name: 'Orders A2A'}]})
        );
        resourceQueries.useWorkspaceMcpServersQuery.mockReturnValue(
            mockQuerySuccess({workspaceMcpServers: [{environmentId: '0', id: '8', name: 'Orders MCP'}]})
        );

        const {onSelect} = await renderMenu();

        await openMenu();
        await openEntry(...entryLabels);
        await userEvent.click(await screen.findByText(resourceName));

        expect(onSelect).toHaveBeenCalledWith(selection);
    });

    it('leaves out servers of other environments and executions that never became a job', async () => {
        environment.currentEnvironmentId = 2;

        await renderMenu();
        await openMenu();
        await userEvent.type(screen.getByPlaceholderText('Search resources…'), 'e');

        expect(await screen.findByText('Orders MCP')).toBeInTheDocument();
        expect(screen.queryByText('Development MCP')).not.toBeInTheDocument();
        expect(screen.queryByText('Development A2A')).not.toBeInTheDocument();
        expect(screen.queryByText('Failed Trigger #6')).not.toBeInTheDocument();
    });

    it('fetches a resource section only once it is opened', async () => {
        environment.currentEnvironmentId = 2;

        await renderMenu();
        await openMenu();

        expect(resourceQueries.useGetApiCollectionsQuery).toHaveBeenLastCalledWith({environmentId: 2, id: 1}, false);

        await openEntry('APIs and Servers', 'API Collections');

        expect(resourceQueries.useGetApiCollectionsQuery).toHaveBeenLastCalledWith({environmentId: 2, id: 1}, true);
        expect(resourceQueries.useGetAssetFilesQuery).toHaveBeenLastCalledWith(
            {environment: 2, workspaceId: '1'},
            {enabled: false}
        );
    });

    describe('executions on later pages', () => {
        const mockExecutionPages = (pages: object[], options: object) =>
            resourceQueries.useGetWorkspaceProjectWorkflowExecutionsInfiniteQuery.mockReturnValue({
                ...mockQuerySuccess({pages}),
                isFetchingNextPage: false,
                ...options,
            });

        const latestPage = {content: [{id: 5, job: {label: 'Sync Orders'}}]};

        it('loads older executions while searching and lists each of them once', async () => {
            const olderPage = {
                content: [
                    {id: 5, job: {label: 'Sync Orders'}},
                    {id: 1, job: {label: 'Import Leads'}},
                ],
            };

            const fetchNextPage = vi.fn(() =>
                mockExecutionPages([latestPage, olderPage], {fetchNextPage, hasNextPage: false})
            );

            mockExecutionPages([latestPage], {fetchNextPage, hasNextPage: true});

            const {onSelect} = await renderMenu();

            await openMenu();
            await openEntry('Workflows', 'Executions');
            await userEvent.type(screen.getByPlaceholderText('Search resources…'), '#1');

            expect(await screen.findByText('No matching Executions so far.')).toBeInTheDocument();

            await userEvent.click(screen.getByText('Load older Executions…'));

            expect(fetchNextPage).toHaveBeenCalledTimes(1);
            expect(await screen.findByText('Import Leads #1')).toBeInTheDocument();
            expect(screen.queryByText('Load older Executions…')).not.toBeInTheDocument();

            await userEvent.clear(screen.getByPlaceholderText('Search resources…'));

            expect(await screen.findAllByText('Sync Orders #5')).toHaveLength(1);

            await userEvent.click(screen.getByText('Import Leads #1'));

            expect(onSelect).toHaveBeenCalledWith({id: '1', kind: 'workflowExecution', name: 'Import Leads #1'});
        });

        it('does not request another page while one is loading', async () => {
            const fetchNextPage = vi.fn();

            mockExecutionPages([latestPage], {fetchNextPage, hasNextPage: true, isFetchingNextPage: true});

            await renderMenu();
            await openMenu();
            await openEntry('Workflows', 'Executions');

            expect((await screen.findByText('Loading…')).closest('[cmdk-item]')).toHaveAttribute(
                'aria-disabled',
                'true'
            );
        });
    });

    it('shows a spinner while a section loads', async () => {
        resourceQueries.useGetApiCollectionsQuery.mockReturnValue(mockQuerySuccess(undefined, true));

        await renderMenu();
        await openMenu();
        await openEntry('APIs and Servers', 'API Collections');

        expect(await screen.findByRole('status')).toHaveTextContent('Loading…');
        expect(screen.queryByText('No API Collections.')).not.toBeInTheDocument();
    });

    it('says when a resource section failed to load', async () => {
        resourceQueries.useGetApiCollectionsQuery.mockReturnValue({data: undefined, isError: true, isLoading: false});

        await renderMenu();
        await openMenu();
        await openEntry('APIs and Servers', 'API Collections');

        expect(await screen.findByText('Failed to load API Collections.')).toBeInTheDocument();
    });

    it('does not fetch projects while the picker is closed', async () => {
        await renderMenu();

        expect(mockUseGetWorkspaceProjectsQuery).toHaveBeenLastCalledWith({id: 1}, false);
    });

    it('does not fetch AI Agents while the picker is closed, and fetches them once open', async () => {
        await renderMenu();

        expect(mockUseAiAgentsQuery).toHaveBeenLastCalledWith({workspaceId: '1'}, {enabled: false});

        await openMenu();

        expect(mockUseAiAgentsQuery).toHaveBeenLastCalledWith({workspaceId: '1'}, {enabled: true});
    });

    describe('AI Agents', () => {
        it('fires onSelect with kind=aiAgent after picking an agent from the AI Agents list', async () => {
            const {onSelect} = await renderMenu();

            await openMenu();

            await userEvent.click(screen.getByText('AI Agents'));
            await userEvent.click(await screen.findByText('Sales Agent'));

            expect(onSelect).toHaveBeenCalledWith({id: '43', kind: 'aiAgent', name: 'Sales Agent'});
        });

        it('lists matching agents when searching from the root menu', async () => {
            await renderMenu();
            await openMenu();

            await userEvent.type(screen.getByPlaceholderText('Search resources…'), 'support');

            await waitFor(() => {
                expect(screen.getByText('Support Agent')).toBeInTheDocument();
            });

            expect(screen.queryByText('Sales Agent')).not.toBeInTheDocument();
        });
    });

    it('fetches the projects of the given workspace once open', async () => {
        await renderMenu();
        await openMenu();

        expect(mockUseGetWorkspaceProjectsQuery).toHaveBeenCalledWith({id: 1}, true);
    });

    it('does not fetch projects for an unknown workspace', async () => {
        await renderMenu({open: true, workspaceId: 0});

        expect(mockUseGetWorkspaceProjectsQuery).toHaveBeenLastCalledWith({id: 0}, false);
    });

    describe('workflow → project drill-down', () => {
        it('lists the projects that have workflows after clicking Workflows', async () => {
            await renderMenu();
            await openMenu();

            await userEvent.click(screen.getByText('Workflows'));

            await waitFor(() => {
                expect(screen.getByText('Workflows (pick a project)')).toBeInTheDocument();
                expect(screen.getByText('Alpha Project')).toBeInTheDocument();
                expect(screen.getByText('Beta Project')).toBeInTheDocument();
            });

            expect(screen.queryByText('Empty Project')).not.toBeInTheDocument();
        });

        it("shows only the selected project's workflows", async () => {
            await renderMenu();
            await openMenu();

            await drillIntoProject('Beta Project');

            await waitFor(() => {
                expect(screen.getByText('Beta Checkout')).toBeInTheDocument();
                expect(screen.getByText('Beta Refund')).toBeInTheDocument();
            });

            expect(screen.queryByText('Alpha Onboarding')).not.toBeInTheDocument();
            expect(mockUseGetProjectWorkflowsQuery).toHaveBeenLastCalledWith(20, true);
        });

        it('fires onSelect with the projectId and projectWorkflowId after picking a workflow', async () => {
            const {onSelect} = await renderMenu();

            await openMenu();
            await drillIntoProject('Alpha Project');

            await userEvent.click(await screen.findByText('Alpha Onboarding'));

            expect(onSelect).toHaveBeenCalledTimes(1);
            expect(onSelect).toHaveBeenCalledWith({
                id: 'wf-alpha-onboarding',
                kind: 'workflow',
                name: 'Alpha Onboarding',
                projectId: '10',
                projectWorkflowId: 101,
            });

            await waitFor(() => {
                expect(screen.queryByText('Alpha Onboarding')).not.toBeInTheDocument();
            });
        });

        it('leaves out a workflow that has no project workflow id', async () => {
            mockUseGetProjectWorkflowsQuery.mockImplementation(
                () =>
                    mockQuerySuccess([
                        {id: 'wf-beta-checkout', label: 'Beta Checkout', projectWorkflowId: 201},
                        {id: 'wf-beta-draft', label: 'Beta Draft'},
                    ]) as never
            );

            await renderMenu();
            await openMenu();

            await drillIntoProject('Beta Project');

            await waitFor(() => {
                expect(screen.getByText('Beta Checkout')).toBeInTheDocument();
            });

            expect(screen.queryByText('Beta Draft')).not.toBeInTheDocument();
        });

        it('steps back from a project to the project list', async () => {
            await renderMenu();
            await openMenu();

            await drillIntoProject('Alpha Project');

            await userEvent.click(await screen.findByText('Back'));

            await waitFor(() => {
                expect(screen.getByText('Workflows (pick a project)')).toBeInTheDocument();
            });
        });

        it('shows an empty message for a project without workflows', async () => {
            mockUseGetProjectWorkflowsQuery.mockImplementation(() => mockQuerySuccess([]) as never);

            await renderMenu();
            await openMenu();

            await drillIntoProject('Alpha Project');

            expect(await screen.findByText('No workflows.')).toBeInTheDocument();
        });
    });

    describe('search', () => {
        const search = async (text: string) => {
            await renderMenu();
            await openMenu();

            await userEvent.type(screen.getByPlaceholderText('Search resources…'), text);
        };

        it('shows only the sections with a match', async () => {
            await search('handbook');

            expect(await screen.findByText('Handbook')).toBeInTheDocument();
            expect(screen.getByText('Knowledge Bases')).toBeInTheDocument();
            expect(screen.queryByText('Files')).not.toBeInTheDocument();
            expect(screen.queryByText('AI Agents')).not.toBeInTheDocument();
            expect(screen.queryByText('Workflows (pick a project)')).not.toBeInTheDocument();
            expect(screen.queryByText(/^No /)).not.toBeInTheDocument();
        });

        it('says once that nothing matches', async () => {
            await search('zzz');

            expect(await screen.findByText('No matching resources.')).toBeInTheDocument();
            expect(screen.getAllByText(/^No /)).toHaveLength(1);
        });

        it('shows the matches found so far while another section is still loading', async () => {
            resourceQueries.useGetAssetFilesQuery.mockReturnValue(mockQuerySuccess(undefined, true));

            await search('handbook');

            expect(await screen.findByText('Handbook')).toBeInTheDocument();
            expect(screen.getAllByRole('status')).toHaveLength(1);
            expect(screen.queryByText('No matching resources.')).not.toBeInTheDocument();
        });

        it('keeps the error of a section that failed to load', async () => {
            const failedQuery = {data: undefined, isError: true, isLoading: false};

            resourceQueries.useGetAssetFilesQuery.mockReturnValue(failedQuery);
            mockUseAiAgentsQuery.mockReturnValue(failedQuery as never);
            mockUseGetWorkspaceProjectsQuery.mockReturnValue(failedQuery as never);

            await search('zzz');

            expect(await screen.findByText('Failed to load Files.')).toBeInTheDocument();
            expect(screen.getByText('Failed to load AI Agents.')).toBeInTheDocument();
            expect(screen.getByText('Failed to load projects.')).toBeInTheDocument();
            expect(screen.queryByText('No matching resources.')).not.toBeInTheDocument();
        });

        it('still offers older executions when none of the loaded ones match', async () => {
            const fetchNextPage = vi.fn();

            resourceQueries.useGetWorkspaceProjectWorkflowExecutionsInfiniteQuery.mockReturnValue({
                ...mockQuerySuccess({pages: [{content: [{id: 5, job: {label: 'Sync Orders'}}]}]}),
                fetchNextPage,
                hasNextPage: true,
                isFetchingNextPage: false,
            });

            await search('zzz');

            expect(screen.queryByText('Executions')).not.toBeInTheDocument();

            await userEvent.click(await screen.findByText('Load older Executions…'));

            expect(fetchNextPage).toHaveBeenCalledTimes(1);
        });

        it('finds a grouped entry by its own name and opens it', async () => {
            await search('tables');

            expect(await screen.findByText('Data Tables')).toBeInTheDocument();

            await openEntry('Data Tables');

            expect(await screen.findByText('customers')).toBeInTheDocument();
        });

        it('searches only the resources of the opened group', async () => {
            await renderMenu();
            await openMenu();
            await openEntry('Data');

            await userEvent.type(screen.getByPlaceholderText('Search resources…'), 'o');

            expect(await screen.findByText('Handbook')).toBeInTheDocument();
            expect(screen.getByText('customers')).toBeInTheDocument();
            expect(screen.queryByText('Orders API')).not.toBeInTheDocument();
            expect(screen.queryByText('Support Agent')).not.toBeInTheDocument();
            expect(screen.queryByText('Workflows (pick a project)')).not.toBeInTheDocument();
        });

        it('filters projects by name from the root menu', async () => {
            await renderMenu();
            await openMenu();

            await userEvent.type(screen.getByPlaceholderText('Search resources…'), 'beta');

            await waitFor(() => {
                expect(screen.getAllByText('Beta Project')).toHaveLength(2);
            });

            expect(screen.queryByText('Alpha Project')).not.toBeInTheDocument();
        });

        it("filters the selected project's workflows by name", async () => {
            await renderMenu();
            await openMenu();

            await drillIntoProject('Beta Project');

            await userEvent.type(screen.getByPlaceholderText('Search resources…'), 'refund');

            await waitFor(() => {
                expect(screen.getByText('Beta Refund')).toBeInTheDocument();
            });

            expect(screen.queryByText('Beta Checkout')).not.toBeInTheDocument();
        });
    });

    describe('controlled open state', () => {
        it('renders the menu body when open is true without the trigger being clicked', async () => {
            await renderMenu({open: true});

            await waitFor(() => {
                expect(screen.getByText('Workflows')).toBeInTheDocument();
            });
        });

        it('reports the close back through onOpenChange when a workflow is picked', async () => {
            const onOpenChange = vi.fn();

            await renderMenu({onOpenChange, open: true});

            await drillIntoProject('Alpha Project');

            await userEvent.click(await screen.findByText('Alpha Onboarding'));

            await waitFor(() => {
                expect(onOpenChange).toHaveBeenCalledWith(false);
            });
        });
    });

    describe('Show-more pagination', () => {
        it('caps the workflow list and reveals more on demand', async () => {
            const manyWorkflows = Array.from({length: 25}, (_, index) => ({
                id: `wf-${index}`,
                label: `Workflow ${String(index).padStart(2, '0')}`,
                projectWorkflowId: 1000 + index,
            }));

            mockUseGetProjectWorkflowsQuery.mockImplementation(() => mockQuerySuccess(manyWorkflows) as never);

            await renderMenu();
            await openMenu();

            await drillIntoProject('Alpha Project');

            expect(await screen.findByText('Workflow 19')).toBeInTheDocument();
            expect(screen.queryByText('Workflow 20')).not.toBeInTheDocument();

            await userEvent.click(screen.getByText('Show 5 more…'));

            expect(await screen.findByText('Workflow 24')).toBeInTheDocument();
        });
    });
});
