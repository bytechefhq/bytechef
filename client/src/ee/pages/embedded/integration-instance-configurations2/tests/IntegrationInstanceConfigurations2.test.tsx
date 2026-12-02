import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {render, screen, userEvent, within} from '@/shared/util/test-utils';
import {ReactNode} from 'react';
import {MemoryRouter, Route, Routes} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import IntegrationInstanceConfigurations2 from '../IntegrationInstanceConfigurations2';

const CONFIGURATIONS = [
    {
        enabled: true,
        environmentId: 2,
        id: 1,
        integration: {componentName: 'slack', id: 10, multipleInstances: false, name: 'Slack'},
        integrationId: 10,
        integrationInstanceConfigurationWorkflows: [
            {enabled: true, lastExecutionDate: new Date('2026-11-25T10:00:00Z'), workflowId: 'a'},
            {enabled: false, workflowId: 'b'},
        ],
        integrationVersion: 2,
        name: 'Production',
        tags: [],
    },
    {
        enabled: false,
        environmentId: 2,
        id: 2,
        integration: {componentName: 'slack', id: 10, multipleInstances: false, name: 'Slack'},
        integrationId: 10,
        integrationInstanceConfigurationWorkflows: [],
        integrationVersion: 3,
        name: 'Staging',
        tags: [],
    },
    {
        enabled: true,
        environmentId: 2,
        id: 3,
        integration: {componentName: 'hubspot', id: 20, multipleInstances: false, name: 'HubSpot'},
        integrationId: 20,
        integrationInstanceConfigurationWorkflows: [
            {enabled: true, lastExecutionDate: new Date('2026-11-01T10:00:00Z'), workflowId: 'c'},
        ],
        integrationVersion: 1,
        name: 'Default',
        tags: [],
    },
];

const hoisted = vi.hoisted(() => ({
    configurations: undefined as unknown[] | undefined,
    configurationsLoading: false,
    hasScope: true,
}));

vi.mock('@/shared/hooks/useHasEmbeddedScope', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/hooks/useHasEmbeddedScope')>()),
    useHasEmbeddedScope: () => hoisted.hasScope,
}));

vi.mock('@/ee/shared/queries/embedded/integrationInstanceConfigurations.queries', () => ({
    IntegrationInstanceConfigurationKeys: {integrationInstanceConfigurations: ['integrationInstanceConfigurations']},
    useGetIntegrationInstanceConfigurationsQuery: () => ({
        data: hoisted.configurations,
        error: null,
        isLoading: hoisted.configurationsLoading,
    }),
}));

vi.mock('@/ee/shared/queries/embedded/integrations.queries', () => ({
    useGetIntegrationsQuery: () => ({
        data: [
            {componentName: 'hubspot', id: 20, name: 'HubSpot'},
            {componentName: 'slack', id: 10, name: 'Slack'},
        ],
        error: null,
        isLoading: false,
    }),
}));

vi.mock('@/ee/shared/queries/embedded/integrationInstanceConfigurationTags.queries', () => ({
    useGetIntegrationInstanceConfigurationTagsQuery: () => ({data: [], error: null, isLoading: false}),
}));

vi.mock('@/ee/shared/queries/embedded/componentDefinitions.queries', () => ({
    useGetComponentDefinitionsQuery: () => ({data: []}),
}));

vi.mock('@/shared/queries/platform/taskDispatcherDefinitions.queries', () => ({
    useGetTaskDispatcherDefinitionsQuery: () => ({data: []}),
}));

vi.mock('@/shared/middleware/graphql', () => ({
    useMcpIntegrationInstanceConfigurationsQuery: () => ({data: undefined}),
}));

vi.mock('@/shared/stores/useFeatureFlagsStore', () => ({
    useFeatureFlagsStore: () => () => false,
}));

vi.mock('../hooks/useLatestPublishedIntegrationVersions', () => ({
    useLatestPublishedIntegrationVersions: () =>
        new Map([
            [10, 3],
            [20, 1],
        ]),
}));

vi.mock(
    '@/ee/pages/embedded/integration-instance-configurations/components/integration-instance-configuration-list/useIntegrationInstanceConfigurationListItemActions',
    () => ({
        useIntegrationInstanceConfigurationListItemActions: (configuration: {name: string}) => ({
            canEditConfiguration: hoisted.hasScope,
            dialogs: null,
            enabledSwitch: null,
            menu: <button aria-label={`More actions for ${configuration.name}`} />,
            openUpdateIntegrationVersion: vi.fn(),
            updateIntegrationInstanceConfigurationTagsMutation: {mutate: vi.fn()},
        }),
    })
);

vi.mock(
    '@/ee/pages/embedded/integration-instance-configurations/components/integration-instance-configuration-workflow-list/IntegrationInstanceConfigurationWorkflowList',
    () => ({
        default: ({integrationInstanceConfigurationName}: {integrationInstanceConfigurationName: string}) => (
            <p>{`Workflows of ${integrationInstanceConfigurationName}`}</p>
        ),
    })
);

vi.mock(
    '@/ee/pages/embedded/integration-instance-configurations/components/integration-instance-configuration-workflow-executions-sheet/IntegrationInstanceConfigurationWorkflowExecutionsSheet',
    () => ({default: () => null})
);

vi.mock(
    '@/ee/pages/embedded/integration-instance-configurations/components/integration-instance-configuration-dialog/IntegrationInstanceConfigurationDialog',
    () => ({default: ({triggerNode}: {triggerNode?: ReactNode}) => triggerNode ?? null})
);

vi.mock(
    '@/ee/pages/embedded/integration-instance-configurations/components/IntegrationInstanceConfigurationsEmptyState',
    () => ({
        default: () => <p>No configurations yet</p>,
    })
);

vi.mock('@/shared/layout/LayoutContainer', () => ({
    default: ({
        children,
        header,
        leftSidebarHidden,
    }: {
        children: ReactNode;
        header: ReactNode;
        leftSidebarHidden?: boolean;
    }) => (
        <div data-left-sidebar-hidden={String(!!leftSidebarHidden)} data-testid="layout-container">
            {header}

            {children}
        </div>
    ),
}));

const renderPage = (initialEntry = '/embedded/configurations2') =>
    render(
        <TooltipProvider>
            <MemoryRouter initialEntries={[initialEntry]}>
                <Routes>
                    <Route element={<IntegrationInstanceConfigurations2 />} path="/embedded/configurations2" />
                </Routes>
            </MemoryRouter>
        </TooltipProvider>
    );

const getRowIds = (listName: string) =>
    within(screen.getByRole('list', {name: listName}))
        .getAllByRole('listitem')
        .map((row) => row.getAttribute('data-configuration-id'));

const getRow = (configurationId: string) =>
    screen.getAllByRole('listitem').find((row) => row.getAttribute('data-configuration-id') === configurationId)!;

describe('IntegrationInstanceConfigurations2', () => {
    beforeEach(() => {
        hoisted.hasScope = true;

        environmentStore.setState({currentEnvironmentId: 2});
        hoisted.configurations = CONFIGURATIONS;
        hoisted.configurationsLoading = false;
    });

    it('hides the create button from a member who may not create a configuration', () => {
        hoisted.hasScope = false;

        renderPage();

        expect(screen.queryByRole('button', {name: 'New Configuration'})).not.toBeInTheDocument();
    });

    it('groups the configurations by integration', () => {
        renderPage();

        expect(screen.getByRole('heading', {name: /All configurations/})).toHaveTextContent('3');
        expect(getRowIds('HubSpot')).toEqual(['3']);
        expect(getRowIds('Slack')).toEqual(['1', '2']);
    });

    it('lists every configuration in one list when grouping is off, naming each integration', () => {
        renderPage('/embedded/configurations2?group=none');

        expect(getRowIds('Configurations')).toEqual(['3', '1', '2']);
        expect(within(getRow('1')).getByText('Slack')).toBeInTheDocument();
    });

    it('shows workflow counts, version and an offered update', () => {
        renderPage();

        const productionRow = getRow('1');

        expect(within(productionRow).getByText('1 of 2 workflows')).toBeInTheDocument();
        expect(within(productionRow).getByText('V2')).toBeInTheDocument();
        expect(within(productionRow).getByRole('button', {name: 'Update Production to V3'})).toBeInTheDocument();
        expect(within(getRow('2')).queryByRole('button', {name: /^Update/})).not.toBeInTheDocument();
    });

    it('offers no update to a member who may not edit the configuration', () => {
        hoisted.hasScope = false;

        renderPage();

        expect(within(getRow('1')).getByText('V2')).toBeInTheDocument();
        expect(within(getRow('1')).queryByRole('button', {name: /^Update/})).not.toBeInTheDocument();
    });

    it('filters by status from the URL', () => {
        renderPage('/embedded/configurations2?group=none&status=disabled');

        expect(getRowIds('Configurations')).toEqual(['2']);
    });

    it('searches configuration and integration names', async () => {
        renderPage('/embedded/configurations2?group=none');

        await userEvent.type(screen.getByRole('searchbox', {name: 'Search configurations'}), 'hub');

        expect(getRowIds('Configurations')).toEqual(['3']);
    });

    it('sorts by last run from the column header', async () => {
        renderPage('/embedded/configurations2?group=none');

        await userEvent.click(screen.getByRole('button', {name: /^Last run: sort/}));

        expect(getRowIds('Configurations')).toEqual(['1', '3', '2']);
    });

    it('opens a configuration to show its workflows', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'Toggle Production'}));

        expect(screen.getByText('Workflows of Production')).toBeInTheDocument();
        expect(within(getRow('2')).queryByRole('button', {name: 'Toggle Staging'})).not.toBeInTheDocument();
    });

    it('offers a new configuration from the header', () => {
        renderPage();

        expect(screen.getByRole('button', {name: 'New Configuration'})).toBeInTheDocument();
    });

    it('shows the first-run state with the sidebar hidden when there are no configurations', () => {
        hoisted.configurations = [];

        renderPage();

        expect(screen.getByText('No configurations yet')).toBeInTheDocument();
        expect(screen.getByTestId('layout-container')).toHaveAttribute('data-left-sidebar-hidden', 'true');
    });

    it('says nothing matches a sidebar filter that has no configurations', () => {
        hoisted.configurations = [];

        renderPage('/embedded/configurations2?integrationId=99');

        expect(screen.getByText('No matching configurations')).toBeInTheDocument();
        expect(screen.getByTestId('layout-container')).toHaveAttribute('data-left-sidebar-hidden', 'false');
    });

    it('shows placeholders while loading', () => {
        hoisted.configurations = undefined;
        hoisted.configurationsLoading = true;

        renderPage();

        expect(screen.getByTestId('list-header-skeleton')).toBeInTheDocument();
        expect(screen.getByLabelText('Loading configurations')).toHaveAttribute('aria-busy', 'true');
    });
});
