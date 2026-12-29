import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import useRetainedListStateStore from '@/shared/stores/useRetainedListStateStore';
import {render, screen, userEvent, waitFor, within} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {ReactNode} from 'react';
import {Link, MemoryRouter, useLocation} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import Automations2 from '../Automations2';

const PROJECTS = [
    {
        categoryId: '1',
        codeWorkflowDraftPublishable: null,
        codeWorkflowLanguage: null,
        codeWorkflowProject: false,
        configurationCount: 2,
        description: null,
        id: '10',
        lastPublishedDate: '2026-03-01T10:00:00Z',
        lastPublishedVersion: 2,
        name: 'Alpha',
        permissionExpression: null,
        published: true,
        tagIds: ['5'],
        unpublishedChanges: false,
        version: 3,
        workflowTemplates: [
            {
                components: [],
                description: null,
                label: 'Sync contacts',
                lastModifiedDate: '2026-01-10T10:00:00Z',
                multipleCopiesAllowed: false,
                permissionExpression: null,
                referencesAllowed: true,
                triggers: [],
                workflowId: 'w1',
                workflowUuid: 'uuid-1',
            },
        ],
    },
    {
        categoryId: '2',
        codeWorkflowDraftPublishable: null,
        codeWorkflowLanguage: null,
        codeWorkflowProject: false,
        configurationCount: 0,
        description: null,
        id: '11',
        lastPublishedDate: '2026-02-01T10:00:00Z',
        lastPublishedVersion: 1,
        name: 'Beta',
        permissionExpression: null,
        published: true,
        tagIds: [],
        unpublishedChanges: true,
        version: 2,
        workflowTemplates: [
            {
                components: [],
                description: null,
                label: 'Send digest',
                lastModifiedDate: '2026-04-10T10:00:00Z',
                multipleCopiesAllowed: false,
                permissionExpression: null,
                referencesAllowed: true,
                triggers: [],
                workflowId: 'w2',
                workflowUuid: 'uuid-2',
            },
        ],
    },
    {
        categoryId: '1',
        codeWorkflowDraftPublishable: false,
        codeWorkflowLanguage: 'PYTHON',
        codeWorkflowProject: true,
        configurationCount: 0,
        description: null,
        id: '12',
        lastPublishedDate: null,
        lastPublishedVersion: null,
        name: 'Gamma',
        permissionExpression: null,
        published: false,
        tagIds: [],
        unpublishedChanges: false,
        version: 1,
        workflowTemplates: [],
    },
];

const hoisted = vi.hoisted(() => ({
    categoriesIsLoading: false,
    projects: [] as unknown[],
    toast: vi.fn(),
}));

vi.mock('sonner', async (importOriginal) => ({
    ...(await importOriginal<typeof import('sonner')>()),
    toast: hoisted.toast,
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useAutomationProjectCategoriesQuery: () => ({
        data: {
            automationProjectCategories: [
                {id: '1', name: 'Marketing'},
                {id: '2', name: 'Sales'},
            ],
        },
        error: null,
        isLoading: hoisted.categoriesIsLoading,
    }),
    useAutomationProjectTagsQuery: () => ({
        data: {automationProjectTags: [{id: '5', name: 'crm'}]},
        error: null,
        isLoading: false,
    }),
    useAutomationProjectsQuery: () => ({
        data: {automationProjects: hoisted.projects},
        error: null,
        isLoading: false,
    }),
}));

vi.mock('@/ee/pages/embedded/automations/components/automation-project-list/AutomationProjectListItemPanel', () => ({
    default: ({activeTab, project}: {activeTab: string; project: {name: string}}) => (
        <div data-testid="project-panel">{`${project.name} ${activeTab}`}</div>
    ),
}));

vi.mock('@/ee/pages/embedded/automations/components/automation-executions-sheet/AutomationExecutionsSheet', () => ({
    default: () => null,
}));

vi.mock(
    '@/ee/pages/embedded/automations/components/automation-projects-filter-sidebar/AutomationProjectsFilterSidebar',
    async (importOriginal) => ({
        ...(await importOriginal<
            typeof import('@/ee/pages/embedded/automations/components/automation-projects-filter-sidebar/AutomationProjectsFilterSidebar')
        >()),
        default: () => null,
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

const LocationDisplay = () => {
    const location = useLocation();

    return <div data-testid="location-search">{location.search}</div>;
};

const renderPage = (initialEntry = '/embedded/automations2') =>
    render(
        <QueryClientProvider client={new QueryClient()}>
            <TooltipProvider>
                <MemoryRouter initialEntries={[initialEntry]}>
                    <Link to="/embedded/automations2?projectId=10&tab=configurations">Pick Alpha configurations</Link>

                    <Automations2 />

                    <LocationDisplay />
                </MemoryRouter>
            </TooltipProvider>
        </QueryClientProvider>
    );

const getRowNames = (container: HTMLElement = document.body) =>
    Array.from(container.querySelectorAll('[data-automation-project-id]')).map(
        (row) => row.getAttribute('data-automation-project-name') ?? ''
    );

describe('Automations2', () => {
    beforeEach(() => {
        useRetainedListStateStore.setState({retainedListStates: {}});

        hoisted.categoriesIsLoading = false;
        hoisted.projects = PROJECTS;
        hoisted.toast.mockClear();
    });

    it('lists the projects by name with their contents and publish state', () => {
        renderPage();

        expect(screen.getByRole('heading', {level: 1})).toHaveTextContent('All projects3');
        expect(getRowNames()).toEqual(['Alpha', 'Beta', 'Gamma']);

        const alphaRow = screen.getByRole('listitem', {name: 'Alpha'});

        expect(within(alphaRow).getByText('1 workflow · 2 configurations')).toBeInTheDocument();
        expect(within(alphaRow).getByText('V2 Published')).toBeInTheDocument();
        expect(within(alphaRow).getByText('crm')).toBeInTheDocument();
        expect(
            within(screen.getByRole('listitem', {name: 'Beta'})).getByText('V1 · Unpublished changes')
        ).toBeInTheDocument();

        const gammaRow = screen.getByRole('listitem', {name: 'Gamma'});

        expect(within(gammaRow).getByText('Never published')).toBeInTheDocument();
        expect(within(gammaRow).getByText('Python')).toBeInTheDocument();
    });

    it('shows only never published projects under that status filter', () => {
        renderPage('/embedded/automations2?status=neverPublished');

        expect(getRowNames()).toEqual(['Gamma']);
    });

    it('sorts by the most recently modified workflow template', () => {
        renderPage('/embedded/automations2?sort=modified&dir=desc');

        expect(getRowNames()).toEqual(['Beta', 'Alpha', 'Gamma']);
    });

    it('groups the projects by category', () => {
        renderPage('/embedded/automations2?group=category');

        expect(getRowNames(screen.getByRole('list', {name: 'Marketing'}))).toEqual(['Alpha', 'Gamma']);
        expect(getRowNames(screen.getByRole('list', {name: 'Sales'}))).toEqual(['Beta']);
    });

    it('keeps only the sidebar category projects', () => {
        renderPage('/embedded/automations2?categoryId=2');

        expect(screen.getByRole('heading', {level: 1})).toHaveTextContent('Sales1');
        expect(getRowNames()).toEqual(['Beta']);
    });

    it('narrows the list as you search and offers to clear an empty result', async () => {
        renderPage();

        await userEvent.type(screen.getByRole('searchbox', {name: 'Search projects'}), 'zzz');

        const emptyResult = (await screen.findByText('No projects match “zzz”.')).parentElement!;

        await userEvent.click(within(emptyResult).getByRole('button', {name: 'Clear search'}));

        expect(getRowNames()).toEqual(['Alpha', 'Beta', 'Gamma']);
    });

    it('opens a project on the workflows tab when its row is clicked', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'Toggle Alpha'}));

        expect(screen.getByTestId('project-panel')).toHaveTextContent('Alpha workflows');
    });

    it('opens and marks a project picked in the Command Bar while the list is already shown', async () => {
        const scrollIntoView = vi.spyOn(Element.prototype, 'scrollIntoView');

        renderPage();

        expect(screen.queryByTestId('project-panel')).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('link', {name: 'Pick Alpha configurations'}));

        const alphaRow = screen.getByRole('listitem', {name: 'Alpha'});

        expect(screen.getByTestId('project-panel')).toHaveTextContent('Alpha configurations');
        expect(alphaRow).toHaveAttribute('data-list-arrival');
        expect(screen.getByRole('listitem', {name: 'Beta'})).not.toHaveAttribute('data-list-arrival');

        await waitFor(() => expect(scrollIntoView.mock.contexts).toContain(alphaRow));

        expect(screen.getByTestId('location-search')).toBeEmptyDOMElement();

        scrollIntoView.mockRestore();
    });

    it('opens the workflows of a picked project when no tab is asked for', () => {
        renderPage('/embedded/automations2?projectId=10');

        expect(screen.getByTestId('project-panel')).toHaveTextContent('Alpha workflows');
    });

    it('waits for the categories before it opens the picked project', () => {
        hoisted.categoriesIsLoading = true;

        renderPage('/embedded/automations2?projectId=10&tab=configurations');

        expect(screen.getByTestId('location-search')).toHaveTextContent('?projectId=10&tab=configurations');
    });

    it('clears the search that hides the project picked in the Command Bar', async () => {
        renderPage();

        const searchbox = screen.getByRole('searchbox', {name: 'Search projects'});

        await userEvent.type(searchbox, 'beta');

        await waitFor(() => expect(getRowNames()).toEqual(['Beta']));

        await userEvent.click(screen.getByRole('link', {name: 'Pick Alpha configurations'}));

        expect(searchbox).toHaveValue('');
        expect(screen.getByRole('listitem', {name: 'Alpha'})).toHaveAttribute('data-list-arrival');
    });

    it('says when the picked project is not in the list', () => {
        renderPage('/embedded/automations2?projectId=99');

        expect(hoisted.toast).toHaveBeenCalledWith(expect.stringContaining('The project is not in this list.'));
        expect(screen.queryByTestId('project-panel')).not.toBeInTheDocument();
    });

    it('hides the sidebar and invites the first project when there are none', () => {
        hoisted.projects = [];

        renderPage();

        expect(screen.getByTestId('layout-container')).toHaveAttribute('data-left-sidebar-hidden', 'true');
        expect(screen.getByText('Create your first project')).toBeInTheDocument();
        expect(screen.getByRole('link', {name: /How automations work/})).toHaveAttribute(
            'href',
            'https://docs.bytechef.io/platform/embedded/build/automations'
        );
    });

    it('tells a sidebar filter that matched nothing apart from a first run', () => {
        renderPage('/embedded/automations2?tagId=99');

        expect(screen.getByText('No matching projects')).toBeInTheDocument();
        expect(screen.getByTestId('layout-container')).toHaveAttribute('data-left-sidebar-hidden', 'false');
    });
});
