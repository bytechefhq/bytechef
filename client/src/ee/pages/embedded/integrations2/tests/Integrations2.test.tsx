import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {render, screen, userEvent, within} from '@/shared/util/test-utils';
import {ReactNode} from 'react';
import {MemoryRouter, Route, Routes} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import Integrations2 from '../Integrations2';

const INTEGRATIONS = [
    {
        category: {id: 1, name: 'Messaging'},
        componentName: 'slack',
        developmentConfigurationCount: 1,
        id: 1,
        integrationWorkflowIds: [11, 12],
        lastIntegrationVersion: 3,
        lastModifiedDate: new Date('2026-11-20T10:00:00Z'),
        lastPublishedDate: new Date('2026-11-19T10:00:00Z'),
        name: 'Slack',
        tags: [],
        unpublishedChanges: false,
    },
    {
        componentName: 'hubspot',
        developmentConfigurationCount: 0,
        id: 2,
        integrationWorkflowIds: [],
        lastModifiedDate: new Date('2026-11-25T10:00:00Z'),
        name: 'HubSpot',
        tags: [],
    },
    {
        category: {id: 1, name: 'Messaging'},
        componentName: 'teams',
        developmentConfigurationCount: 2,
        id: 3,
        integrationWorkflowIds: [31],
        lastModifiedDate: new Date('2026-11-01T10:00:00Z'),
        name: 'Microsoft Teams',
        tags: [],
    },
];

const hoisted = vi.hoisted(() => ({
    hasScope: true,
    integrations: undefined as unknown[] | undefined,
    integrationsLoading: false,
}));

vi.mock('@/shared/hooks/useHasEmbeddedScope', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/hooks/useHasEmbeddedScope')>()),
    useHasEmbeddedScope: () => hoisted.hasScope,
}));

vi.mock('@/ee/shared/queries/embedded/integrations.queries', () => ({
    IntegrationKeys: {integrations: ['integrations']},
    useGetIntegrationsQuery: () => ({data: hoisted.integrations, error: null, isLoading: hoisted.integrationsLoading}),
}));

vi.mock('@/ee/shared/queries/embedded/integrationCategories.queries', () => ({
    useGetIntegrationCategoriesQuery: () => ({data: [{id: 1, name: 'Messaging'}], error: null, isLoading: false}),
}));

vi.mock('@/ee/shared/queries/embedded/integrationTags.quries', () => ({
    useGetIntegrationTagsQuery: () => ({data: [], error: null, isLoading: false}),
}));

vi.mock('@/ee/shared/queries/embedded/componentDefinitions.queries', () => ({
    useGetComponentDefinitionsQuery: () => ({data: []}),
}));

vi.mock('@/shared/queries/platform/taskDispatcherDefinitions.queries', () => ({
    useGetTaskDispatcherDefinitionsQuery: () => ({data: []}),
}));

vi.mock('@/shared/stores/useFeatureFlagsStore', () => ({
    useFeatureFlagsStore: () => () => false,
}));

vi.mock('@/ee/pages/embedded/integrations/components/integration-list/useIntegrationListItemActions', () => ({
    useIntegrationListItemActions: ({activeTab, integration}: {activeTab?: string; integration: {name: string}}) => ({
        defaultTab: 'workflows',
        dialogs: null,
        menu: <button aria-label={`More actions for ${integration.name}`} />,
        tabs: <p>{`${activeTab} tab of ${integration.name}`}</p>,
        updateIntegrationTagsMutation: {},
    }),
}));

vi.mock('@/shared/components/TagList', () => ({default: () => null}));

vi.mock('@/ee/pages/embedded/integrations/components/integration-workflow-list/IntegrationWorkflowList', () => ({
    default: () => null,
}));

vi.mock(
    '@/ee/pages/embedded/integration-instance-configurations/components/IntegrationInstanceConfigurationsPanel',
    () => ({default: () => null})
);

vi.mock(
    '@/ee/pages/embedded/integration-instance-configurations/components/integration-instance-configuration-workflow-executions-sheet/IntegrationInstanceConfigurationWorkflowExecutionsSheet',
    () => ({default: () => null})
);

vi.mock('@/ee/pages/embedded/integrations/components/IntegrationDialog', () => ({
    default: () => <div data-testid="integration-dialog" />,
}));

vi.mock('@/ee/pages/embedded/integrations/components/NewIntegrationCodeWorkflowDialog', () => ({default: () => null}));

vi.mock('@/pages/platform/code-workflow/components/ImportCodeWorkflowDialog', () => ({default: () => null}));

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

vi.mock('@/shared/layout/CategoryTagLeftSidebarNav', () => ({default: () => null}));

const renderPage = (initialEntry = '/embedded/integrations2') =>
    render(
        <TooltipProvider>
            <MemoryRouter initialEntries={[initialEntry]}>
                <Routes>
                    <Route element={<Integrations2 />} path="/embedded/integrations2" />
                </Routes>
            </MemoryRouter>
        </TooltipProvider>
    );

const getRowIds = () =>
    within(screen.getByRole('list', {name: 'Integrations'}))
        .getAllByRole('listitem')
        .map((row) => row.getAttribute('data-integration-id'));

const getRow = (integrationId: string) =>
    screen.getAllByRole('listitem').find((row) => row.getAttribute('data-integration-id') === integrationId)!;

describe('Integrations2', () => {
    beforeEach(() => {
        hoisted.hasScope = true;

        hoisted.integrations = INTEGRATIONS;
        hoisted.integrationsLoading = false;
    });

    it('hides the create button from a member who may not create an integration', () => {
        hoisted.hasScope = false;

        renderPage();

        expect(screen.queryByRole('button', {name: 'Create Integration'})).not.toBeInTheDocument();
    });

    it('lists the integrations by name with their counts and publish state', () => {
        renderPage();

        expect(screen.getByRole('heading', {name: /All integrations/})).toHaveTextContent('3');
        expect(getRowIds()).toEqual(['2', '3', '1']);
        expect(within(getRow('1')).getByText('2 workflows · 1 configuration')).toBeInTheDocument();
        expect(within(getRow('1')).getByText('V2 Published')).toBeInTheDocument();
        expect(within(getRow('2')).getByText('Connection only')).toBeInTheDocument();
        expect(within(getRow('3')).getByText('Never published')).toBeInTheDocument();
    });

    it('links a name with workflows to its first workflow', () => {
        renderPage();

        expect(within(getRow('1')).getByRole('link', {name: 'Slack'})).toHaveAttribute(
            'href',
            '/embedded/integrations/1/integration-workflows/11'
        );
        expect(within(getRow('2')).queryByRole('link')).not.toBeInTheDocument();
    });

    it('filters by publish state from the URL', () => {
        renderPage('/embedded/integrations2?status=connectionOnly');

        expect(getRowIds()).toEqual(['2']);
    });

    it('sorts by last modified from the column header', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: /^Modified: sort/}));

        expect(getRowIds()).toEqual(['2', '1', '3']);
    });

    it('searches the integrations by name', async () => {
        renderPage();

        await userEvent.type(screen.getByRole('searchbox', {name: 'Search integrations'}), 'teams');

        expect(await screen.findByText('Microsoft Teams')).toBeInTheDocument();
        expect(getRowIds()).toEqual(['3']);
    });

    it('groups the integrations by category', () => {
        renderPage('/embedded/integrations2?group=category');

        expect(screen.getByRole('list', {name: 'Messaging'})).toBeInTheDocument();
        expect(screen.getByRole('list', {name: 'No category'})).toBeInTheDocument();
    });

    it('opens a row on its workflows tab', async () => {
        renderPage();

        await userEvent.click(within(getRow('1')).getByRole('button', {name: 'Toggle Slack'}));

        expect(screen.getByText('workflows tab of Slack')).toBeInTheDocument();
    });

    it('opens the configurations tab a link asks for', () => {
        renderPage('/embedded/integrations2?integrationId=3&tab=configurations');

        expect(screen.getByText('configurations tab of Microsoft Teams')).toBeInTheDocument();
    });

    it('keeps the create menu in the header', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'Create Integration'}));

        expect(screen.getByTestId('integration-dialog')).toBeInTheDocument();
    });

    it('guides the first integration when there are none', () => {
        hoisted.integrations = [];

        renderPage();

        expect(screen.getByTestId('layout-container')).toHaveAttribute('data-left-sidebar-hidden', 'true');
        expect(screen.getByText('Create your first integration')).toBeInTheDocument();
    });

    it('says no integration matches a category without any', () => {
        hoisted.integrations = [];

        renderPage('/embedded/integrations2?categoryId=9');

        expect(screen.getByText('No matching integrations')).toBeInTheDocument();
        expect(screen.getByTestId('layout-container')).toHaveAttribute('data-left-sidebar-hidden', 'false');
    });

    it('shows placeholders while loading', () => {
        hoisted.integrations = undefined;
        hoisted.integrationsLoading = true;

        renderPage();

        expect(screen.getByTestId('list-header-skeleton')).toBeInTheDocument();
        expect(screen.getByLabelText('Loading integrations')).toHaveAttribute('aria-busy', 'true');
    });
});
