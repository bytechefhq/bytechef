import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {EditionType, applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {render, screen, userEvent, waitFor, within} from '@/shared/util/test-utils';
import {MemoryRouter, Route, RouterProvider, Routes, createMemoryRouter, useLocation} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import ProjectTemplates from '../ProjectTemplates';

import type {PreBuiltProjectTemplatesQuery} from '@/shared/middleware/graphql';

type PreBuiltProjectTemplateType = PreBuiltProjectTemplatesQuery['preBuiltProjectTemplates'][number];

const hoisted = vi.hoisted(() => ({
    connections: [] as Array<{componentName: string}>,
    error: null as Error | null,
    isFetching: false,
    isLoading: false,
    organizationTemplatesSection: vi.fn(),
    projects: [] as Array<{name: string}>,
    refetch: vi.fn(),
    templates: [] as Array<unknown>,
    usePreBuiltProjectTemplatesQuery: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    usePreBuiltProjectTemplatesQuery: (variables: unknown, options?: {enabled?: boolean}) => {
        hoisted.usePreBuiltProjectTemplatesQuery(variables, options);

        const enabled = options?.enabled !== false;

        return {
            data:
                !enabled || hoisted.isLoading || hoisted.error
                    ? undefined
                    : {preBuiltProjectTemplates: hoisted.templates},
            error: hoisted.error,
            isError: hoisted.error != null,
            isFetching: hoisted.isFetching,
            isLoading: enabled && hoisted.isLoading,
            refetch: hoisted.refetch,
        };
    },
}));

vi.mock('@/ee/pages/automation/templates/components/OrganizationTemplatesSection', () => ({
    default: (props: unknown) => {
        hoisted.organizationTemplatesSection(props);

        return <div data-testid="organization-templates" />;
    },
}));

vi.mock('@/shared/queries/automation/connections.queries', () => ({
    useGetWorkspaceConnectionsQuery: (request: unknown, enabled?: boolean) => ({
        data: enabled ? hoisted.connections : undefined,
    }),
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: (
        selector: (state: {currentEnvironmentId: number; environments: Array<{id: number; name: string}>}) => unknown
    ) => selector({currentEnvironmentId: 1, environments: [{id: 1, name: 'Development'}]}),
}));

vi.mock('@/shared/queries/automation/projects.queries', () => ({
    useGetWorkspaceProjectsQuery: () => ({data: hoisted.projects}),
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: (selector: (state: {currentWorkspaceId: number}) => unknown) =>
        selector({currentWorkspaceId: 7}),
}));

vi.mock('@/components/LazyLoadSVG/LazyLoadSVG', () => ({
    default: ({src}: {src: string}) => <span data-src={src} />,
}));

const component = (name: string, title: string, authorizationRequired?: boolean) => ({
    connection: authorizationRequired === undefined ? null : {authorizationRequired, componentName: name, version: 1},
    icon: `${name}.svg`,
    name,
    title,
    version: 1,
});

const makeTemplate = (
    id: string,
    name: string,
    categories: string[],
    components: ReturnType<typeof component>[],
    featured = false
): PreBuiltProjectTemplateType => ({
    authorName: null,
    categories,
    components: [{key: 'workflow-1', value: components}],
    description: `${name} description`,
    featured,
    id,
    project: {description: null, name},
    projectVersion: 1,
    publicUrl: null,
    workflows: [{id: 'workflow-1', label: 'Workflow'}],
});

const gettingStarted = makeTemplate(
    'getting-started',
    'Getting started',
    ['getting-started'],
    [component('httpClient', 'HTTP Client', false), component('logger', 'Logger')]
);
const supportTriage = makeTemplate(
    'support-triage',
    'Support triage',
    ['support'],
    [component('slack', 'Slack', true)]
);
const salesReport = makeTemplate('sales-report', 'Sales report', ['sales'], [component('gmail', 'Gmail', true)]);

const CurrentSearch = () => <span data-testid="current-search">{useLocation().search}</span>;

const renderProjectTemplates = (initialEntry = '/automation/projects/templates') =>
    render(
        <MemoryRouter initialEntries={[initialEntry]}>
            <TooltipProvider>
                <Routes>
                    <Route
                        element={
                            <>
                                <ProjectTemplates />

                                <CurrentSearch />
                            </>
                        }
                        path="/automation/projects/templates"
                    />
                </Routes>
            </TooltipProvider>
        </MemoryRouter>
    );

describe('ProjectTemplates', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        applicationInfoStore.setState({application: {edition: EditionType.CE}, workflowTemplates: {enabled: true}});

        hoisted.connections = [];
        hoisted.error = null;
        hoisted.isFetching = false;
        hoisted.isLoading = false;
        hoisted.projects = [];
        hoisted.templates = [gettingStarted];
    });

    it('announces loading and shows skeletons in the card shape', () => {
        hoisted.isLoading = true;

        renderProjectTemplates();

        expect(screen.getByRole('status')).toHaveTextContent('Loading project templates');
    });

    it('offers a retry and a way back when the templates fail to load', async () => {
        hoisted.error = new Error('Failed to fetch');

        renderProjectTemplates();

        expect(screen.getByText("Couldn't load project templates")).toBeInTheDocument();
        expect(screen.getByText('Failed to fetch. Check your connection and try again.')).toBeInTheDocument();
        expect(screen.getByRole('link', {name: 'Back to Projects'})).toHaveAttribute('href', '/automation/projects');

        await userEvent.click(screen.getByRole('button', {name: 'Try again'}));

        expect(hoisted.refetch).toHaveBeenCalledTimes(1);
    });

    it('shows the retry in progress', () => {
        hoisted.error = new Error('Failed to fetch');
        hoisted.isFetching = true;

        renderProjectTemplates();

        expect(screen.getByRole('button', {name: 'Trying again…'})).toBeDisabled();
    });

    it('says when the catalog is empty', () => {
        hoisted.templates = [];

        renderProjectTemplates();

        expect(screen.getByText('There are no project templates available to import yet.')).toBeInTheDocument();
        expect(screen.queryByRole('search')).not.toBeInTheDocument();
    });

    it('shows a card per template with the catalog size, and no categories while there is only one', () => {
        renderProjectTemplates();

        expect(screen.getByText('1 template')).toBeInTheDocument();
        expect(screen.getByRole('link', {name: 'Getting started'})).toBeInTheDocument();
        expect(screen.queryByRole('navigation', {name: 'Template categories'})).not.toBeInTheDocument();
    });

    it('marks templates whose name workspace projects already use', () => {
        hoisted.projects = [{name: 'Getting started'}, {name: 'Getting started'}, {name: 'Other'}];

        renderProjectTemplates();

        expect(screen.getByText('2 projects named “Getting started”')).toBeInTheDocument();
    });

    it('lists categories from the templates with counts once there are several', () => {
        hoisted.templates = [gettingStarted, supportTriage, salesReport];

        renderProjectTemplates();

        const categoryLinks = within(screen.getByRole('navigation', {name: 'Template categories'})).getAllByRole(
            'link'
        );

        expect(categoryLinks.map((link) => link.textContent)).toEqual([
            'All3, 3 templates',
            'Getting started1, 1 template',
            'Sales1, 1 template',
            'Support1, 1 template',
        ]);
        expect(screen.getByRole('link', {name: 'Support, 1 template'})).toBeInTheDocument();
    });

    it('filters by the category in the URL', () => {
        hoisted.templates = [gettingStarted, supportTriage, salesReport];

        renderProjectTemplates('/automation/projects/templates?category=support');

        expect(screen.getByRole('link', {name: 'Support, 1 template'})).toHaveAttribute('aria-current', 'page');
        expect(screen.getByRole('link', {name: 'Support triage'})).toBeInTheDocument();
        expect(screen.queryByRole('link', {name: 'Getting started'})).not.toBeInTheDocument();
        expect(screen.getByText('1 of 3 templates')).toBeInTheDocument();
    });

    it('finds templates by the apps they use and keeps the query in the URL', async () => {
        hoisted.templates = [gettingStarted, supportTriage, salesReport];

        renderProjectTemplates();

        await userEvent.type(screen.getByLabelText('Search project templates'), 'slack');

        expect(screen.getByRole('link', {name: 'Support triage'})).toBeInTheDocument();
        expect(screen.queryByRole('link', {name: 'Sales report'})).not.toBeInTheDocument();
        await waitFor(() => {
            expect(screen.getByTestId('current-search')).toHaveTextContent('?q=slack');
        });

        expect(screen.getByText('1 template shown')).toBeInTheDocument();
    });

    it('clears the search with Clear search and returns focus to the search box', async () => {
        renderProjectTemplates('/automation/projects/templates?q=nothing');

        expect(screen.getByText('No project templates match “nothing”')).toBeInTheDocument();

        await userEvent.click(screen.getByText('Clear search', {selector: 'button'}));

        expect(screen.getByLabelText('Search project templates')).toHaveFocus();
        expect(screen.getByLabelText('Search project templates')).toHaveValue('');
        expect(screen.getByRole('link', {name: 'Getting started'})).toBeInTheDocument();
    });

    it('clears the search with Escape', async () => {
        renderProjectTemplates('/automation/projects/templates?q=getting');

        await userEvent.type(screen.getByLabelText('Search project templates'), '{Escape}');

        expect(screen.getByLabelText('Search project templates')).toHaveValue('');
    });

    it('says when other categories hold matches the selected one does not', async () => {
        hoisted.templates = [gettingStarted, supportTriage, salesReport];

        renderProjectTemplates('/automation/projects/templates?category=sales&q=slack');

        expect(screen.getByText('No templates in Sales match “slack”')).toBeInTheDocument();
        expect(screen.getByText('1 template in other categories matches.')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Search all categories'}));

        expect(screen.getByRole('link', {name: 'Support triage'})).toBeInTheDocument();
        expect(screen.getByTestId('current-search')).toHaveTextContent('?q=slack');
    });

    it('leads with a featured template while browsing, above the other templates', () => {
        hoisted.templates = [
            makeTemplate('getting-started', 'Getting started', ['getting-started'], [], true),
            supportTriage,
        ];

        renderProjectTemplates();

        const featured = screen.getByRole('region', {name: 'Featured'});

        expect(within(featured).getByRole('link', {name: 'Getting started'})).toBeInTheDocument();
        expect(within(featured).getByText("What's inside")).toBeInTheDocument();
        expect(
            within(screen.getByRole('region', {name: 'All templates'})).getByRole('link', {name: 'Support triage'})
        ).toBeInTheDocument();
    });

    it('shows a featured template as an ordinary result once filtering', () => {
        hoisted.templates = [
            makeTemplate('getting-started', 'Getting started', ['getting-started'], [], true),
            supportTriage,
        ];

        renderProjectTemplates('/automation/projects/templates?q=getting');

        expect(screen.queryByRole('region', {name: 'Featured'})).not.toBeInTheDocument();
        expect(screen.getByRole('link', {name: 'Getting started'})).toBeInTheDocument();
    });

    it('says which required connections are not set up in the current environment', () => {
        hoisted.templates = [supportTriage];

        renderProjectTemplates();

        expect(screen.getByText('Needs: Slack · 1 not set up in Development')).toBeInTheDocument();
    });

    it('says when the required connections are already set up', () => {
        hoisted.connections = [{componentName: 'slack'}];
        hoisted.templates = [supportTriage];

        renderProjectTemplates();

        expect(screen.getByText('Needs: Slack · all set up in Development')).toBeInTheDocument();
    });

    it('focuses search with the slash key', async () => {
        renderProjectTemplates();

        await userEvent.keyboard('/');

        expect(screen.getByLabelText('Search project templates')).toHaveFocus();
        expect(screen.getByLabelText('Search project templates')).toHaveValue('');
    });

    it('moves from search to the first result with the down arrow', async () => {
        renderProjectTemplates();

        await userEvent.click(screen.getByLabelText('Search project templates'));
        await userEvent.keyboard('{ArrowDown}');

        expect(screen.getByRole('link', {name: 'Getting started'})).toHaveFocus();
    });

    it('opens the only remaining result with Enter', async () => {
        render(
            <MemoryRouter initialEntries={['/automation/projects/templates?q=getting']}>
                <TooltipProvider>
                    <Routes>
                        <Route element={<ProjectTemplates />} path="/automation/projects/templates" />

                        <Route element={<span>Template page</span>} path="/automation/projects/templates/:id" />
                    </Routes>
                </TooltipProvider>
            </MemoryRouter>
        );

        await userEvent.click(screen.getByLabelText('Search project templates'));
        await userEvent.keyboard('{Enter}');

        expect(screen.getByText('Template page')).toBeInTheDocument();
    });

    it('keeps the cursor where the user types inside the search text', async () => {
        const router = createMemoryRouter(
            [
                {
                    element: (
                        <TooltipProvider>
                            <ProjectTemplates />
                        </TooltipProvider>
                    ),
                    path: '/automation/projects/templates',
                },
            ],
            {initialEntries: ['/automation/projects/templates?q=ac']}
        );

        render(<RouterProvider router={router} />);

        const searchInput = await screen.findByLabelText('Search project templates');

        await userEvent.type(searchInput, 'bx', {initialSelectionEnd: 1, initialSelectionStart: 1});

        expect(searchInput).toHaveValue('abxc');

        await waitFor(() => {
            expect(router.state.location.search).toBe('?q=abxc');
        });
    });

    it('shows the organization templates that match the filters above the public ones in EE', () => {
        applicationInfoStore.setState({application: {edition: EditionType.EE}});

        renderProjectTemplates('/automation/projects/templates?category=sales&q=lead');

        expect(screen.getByTestId('organization-templates')).toBeInTheDocument();
        expect(hoisted.organizationTemplatesSection).toHaveBeenLastCalledWith({
            category: 'sales',
            query: 'lead',
            type: 'PROJECT',
        });
    });

    it('does not mount the organization templates in CE', () => {
        renderProjectTemplates();

        expect(hoisted.organizationTemplatesSection).not.toHaveBeenCalled();
    });

    it('neither loads nor shows the public catalog when it is turned off', () => {
        applicationInfoStore.setState({
            application: {edition: EditionType.EE},
            workflowTemplates: {enabled: false},
        });

        hoisted.isLoading = true;

        renderProjectTemplates();

        expect(hoisted.usePreBuiltProjectTemplatesQuery).toHaveBeenCalled();
        expect(hoisted.usePreBuiltProjectTemplatesQuery).not.toHaveBeenCalledWith(
            undefined,
            expect.not.objectContaining({enabled: false})
        );
        expect(screen.getByTestId('organization-templates')).toBeInTheDocument();
        expect(screen.queryByText('No project templates')).not.toBeInTheDocument();
        expect(document.querySelectorAll('[data-slot="skeleton"]')).toHaveLength(0);
        expect(screen.queryByText('0 templates')).not.toBeInTheDocument();
    });

    it('keeps the search and the categories for the organization templates when the catalog is turned off', async () => {
        applicationInfoStore.setState({
            application: {edition: EditionType.EE},
            workflowTemplates: {enabled: false},
        });

        renderProjectTemplates();

        await userEvent.type(screen.getByLabelText('Search project templates'), 'lead');
        await userEvent.click(screen.getByRole('button', {name: 'Sales'}));

        await waitFor(() => {
            expect(hoisted.organizationTemplatesSection).toHaveBeenLastCalledWith({
                category: 'sales',
                query: 'lead',
                type: 'PROJECT',
            });
        });
    });

    it.each([
        {error: new Error('Failed to fetch'), isLoading: false, state: 'fails to load'},
        {error: null, isLoading: true, state: 'loads'},
        {error: null, isLoading: false, state: 'is empty'},
    ])('shows the organization templates while the catalog $state', ({error, isLoading}) => {
        applicationInfoStore.setState({application: {edition: EditionType.EE}});

        hoisted.error = error;
        hoisted.isLoading = isLoading;
        hoisted.templates = [];

        renderProjectTemplates();

        expect(screen.getAllByTestId('organization-templates')).toHaveLength(1);
    });
});
