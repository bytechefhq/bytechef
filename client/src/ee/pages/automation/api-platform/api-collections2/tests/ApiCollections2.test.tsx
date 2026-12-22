import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {render, screen, userEvent, within} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {ReactNode} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import ApiCollections2 from '../ApiCollections2';

const API_COLLECTIONS = [
    {
        contextPath: 'orders',
        description: 'Order endpoints',
        enabled: true,
        endpoints: [{id: 1}, {id: 2}, {id: 3}],
        id: 1,
        lastModifiedDate: new Date('2026-04-01T10:00:00Z'),
        name: 'Orders API',
        projectDeploymentId: 11,
        projectId: 5,
        projectVersion: 3,
        tags: [],
    },
    {
        contextPath: 'billing',
        enabled: true,
        endpoints: [],
        id: 2,
        lastModifiedDate: new Date('2026-03-01T10:00:00Z'),
        name: 'Billing API',
        projectDeploymentId: 12,
        projectId: 5,
        projectVersion: 1,
        tags: [],
    },
    {
        contextPath: 'archive',
        enabled: false,
        endpoints: [{id: 4}],
        id: 3,
        lastModifiedDate: new Date('2026-02-01T10:00:00Z'),
        name: 'Archive API',
        projectDeploymentId: 13,
        projectId: 6,
        projectVersion: 2,
        tags: [],
    },
];

const hoisted = vi.hoisted(() => ({
    apiCollectionsState: {} as Record<string, unknown>,
    canCreateApiCollection: true,
    projectsState: {} as Record<string, unknown>,
    sidebarListPath: undefined as string | undefined,
    tagsState: {} as Record<string, unknown>,
}));

vi.mock('@/ee/shared/mutations/automation/apiCollections.queries', async (importOriginal) => ({
    ...(await importOriginal<object>()),
    useGetApiCollectionsQuery: () => hoisted.apiCollectionsState,
}));

vi.mock('@/ee/shared/mutations/automation/apiCollectionTags.queries', async (importOriginal) => ({
    ...(await importOriginal<object>()),
    useGetApiCollectionTagsQuery: () => hoisted.tagsState,
}));

vi.mock('@/shared/queries/automation/projects.queries', async (importOriginal) => ({
    ...(await importOriginal<object>()),
    useGetWorkspaceProjectsQuery: () => hoisted.projectsState,
}));

vi.mock('@/shared/hooks/useHasWorkspaceScope', () => ({
    useHasWorkspaceScope: (_workspaceId: number | undefined, scope: string) =>
        scope === 'API_PLATFORM_CREATE' ? hoisted.canCreateApiCollection : true,
}));

vi.mock('@/ee/pages/automation/api-platform/api-collections/components/ApiCollectionDialog', () => ({
    default: ({triggerNode}: {triggerNode?: ReactNode}) => <>{triggerNode}</>,
}));

vi.mock('@/ee/pages/automation/api-platform/ApiPlatformLeftSidebarNav', () => ({
    default: ({listPath}: {listPath?: string}) => {
        hoisted.sidebarListPath = listPath;

        return null;
    },
}));

vi.mock('@/ee/pages/automation/api-platform/api-collections/components/ApiCollectionSheet', () => ({
    default: ({apiCollection}: {apiCollection: {name: string}}) => (
        <div aria-label={apiCollection.name} role="dialog" />
    ),
}));

vi.mock('@/ee/pages/automation/api-platform/api-collections/components/hooks/useApiCollectionListItemActions', () => ({
    default: () => ({
        apiCollectionTagIds: [],
        dialogs: null,
        handleEnabledChange: vi.fn(),
        isEnablePending: false,
        menu: null,
        updateApiCollectionTagsMutation: {},
    }),
}));

vi.mock(
    '@/pages/automation/project-deployments/components/project-deployment-workflow-executions-sheet/ProjectDeploymentWorkflowExecutionsSheet',
    () => ({default: () => null})
);

vi.mock('@/shared/layout/LayoutContainer', () => ({
    default: ({
        children,
        header,
        leftSidebarBody,
        leftSidebarHeader,
        leftSidebarHidden,
    }: {
        children: ReactNode;
        header: ReactNode;
        leftSidebarBody?: ReactNode;
        leftSidebarHeader?: ReactNode;
        leftSidebarHidden?: boolean;
    }) => (
        <div data-left-sidebar-hidden={String(!!leftSidebarHidden)} data-testid="layout-container">
            {header}

            {leftSidebarHeader}

            {leftSidebarBody}

            {children}
        </div>
    ),
}));

const renderPage = (initialEntry = '/automation/api-platform/api-collections2') =>
    render(
        <QueryClientProvider client={new QueryClient({defaultOptions: {queries: {retry: false}}})}>
            <TooltipProvider>
                <MemoryRouter initialEntries={[initialEntry]}>
                    <ApiCollections2 />
                </MemoryRouter>
            </TooltipProvider>
        </QueryClientProvider>
    );

const getRowIds = () =>
    within(screen.getByRole('list', {name: 'API collections'}))
        .getAllByRole('listitem')
        .map((row) => row.getAttribute('data-server-id'));

describe('ApiCollections2', () => {
    beforeEach(() => {
        hoisted.canCreateApiCollection = true;
        hoisted.sidebarListPath = undefined;

        hoisted.apiCollectionsState = {data: API_COLLECTIONS, error: null, isLoading: false};
        hoisted.projectsState = {
            data: [
                {id: 5, name: 'Shop'},
                {id: 6, name: 'Legacy'},
            ],
            error: null,
            isLoading: false,
        };
        hoisted.tagsState = {data: [{id: 7, name: 'public'}], error: null, isLoading: false};
    });

    it('lists the collections by name with their endpoints counted and their project version', () => {
        renderPage();

        expect(screen.getByRole('heading', {name: /All API collections/})).toHaveTextContent('3');
        expect(getRowIds()).toEqual(['3', '2', '1']);
        expect(screen.getByText('3 endpoints')).toBeInTheDocument();
        expect(screen.getByText('1 endpoint')).toBeInTheDocument();
        expect(screen.getByText('V3')).toBeInTheDocument();
    });

    it('flags an enabled collection without endpoints and narrows the list to it from the filter menu', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: /^Filter and sort.*1 need attention/}));
        await userEvent.click(screen.getByRole('menuitemradio', {name: /Needs attention/}));

        expect(getRowIds()).toEqual(['2']);
    });

    it('opens the endpoints sheet when a collection name is clicked', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'Billing API'}));

        expect(screen.getByRole('dialog', {name: 'Billing API'})).toBeInTheDocument();
    });

    it('puts the search, the filter menu and the new collection button in the header', () => {
        renderPage();

        const header = screen.getByRole('searchbox', {name: 'Search API collections'}).closest('header');

        expect(header).not.toBeNull();
        expect(within(header!).getByRole('button', {name: 'New API Collection'})).toBeInTheDocument();
    });

    it('hides the new collection button without API_PLATFORM_CREATE', () => {
        hoisted.canCreateApiCollection = false;

        renderPage();

        expect(screen.queryByRole('button', {name: 'New API Collection'})).not.toBeInTheDocument();
    });

    it('offers no create button on a first run without API_PLATFORM_CREATE', () => {
        hoisted.apiCollectionsState = {data: [], error: null, isLoading: false};
        hoisted.canCreateApiCollection = false;

        renderPage();

        expect(screen.getByText('Create your first API collection')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Create API Collection'})).not.toBeInTheDocument();
    });

    it('keeps the sidebar links on the redesigned page', () => {
        renderPage();

        expect(hoisted.sidebarListPath).toBe('api-collections2');
    });

    it('marks the API Platform as beta in the sidebar header', () => {
        renderPage();

        expect(screen.getByText('Beta')).toBeInTheDocument();
    });

    it('titles the page with the project chosen in the sidebar', () => {
        renderPage('/automation/api-platform/api-collections2?projectId=6');

        expect(screen.getByRole('heading', {name: /Legacy/})).toBeInTheDocument();
    });

    it('shows header and list placeholders instead of loading dots while loading', () => {
        hoisted.apiCollectionsState = {data: undefined, error: null, isLoading: true};

        renderPage();

        expect(screen.getByTestId('list-header-skeleton')).toBeInTheDocument();
        expect(screen.getByLabelText('Loading API collections')).toHaveAttribute('aria-busy', 'true');
    });

    it('hides the sidebar and offers the first collection when there are none', () => {
        hoisted.apiCollectionsState = {data: [], error: null, isLoading: false};

        renderPage();

        expect(screen.getByTestId('layout-container')).toHaveAttribute('data-left-sidebar-hidden', 'true');
        expect(screen.getByText('Create your first API collection')).toBeInTheDocument();
        expect(screen.getByRole('link', {name: /How the API Platform works/})).toHaveAttribute(
            'href',
            'https://docs.bytechef.io/platform/automation/deploy/api-platform'
        );
        expect(screen.getByRole('list', {name: 'Getting started'})).toBeInTheDocument();
        expect(screen.getByText('Add endpoints')).toBeInTheDocument();
    });

    it('tells a sidebar filter that matched nothing apart from a first run', () => {
        hoisted.apiCollectionsState = {data: [], error: null, isLoading: false};

        renderPage('/automation/api-platform/api-collections2?tagId=7');

        expect(screen.getByText('No matching API collections')).toBeInTheDocument();
        expect(screen.getByTestId('layout-container')).toHaveAttribute('data-left-sidebar-hidden', 'false');
    });
});
