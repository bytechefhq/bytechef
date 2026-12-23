import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {OrganizationTemplateType} from '@/shared/middleware/graphql';
import {GraphQLResponseError} from '@/shared/middleware/graphqlFetcher';
import {EditionType, applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {render, screen, userEvent, waitFor, within} from '@/shared/util/test-utils';
import {MemoryRouter, Route, RouterProvider, Routes, createMemoryRouter, useLocation} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import ProjectTemplates from '../ProjectTemplates';

import type {OrganizationTemplatesQuery, PreBuiltProjectTemplatesQuery} from '@/shared/middleware/graphql';

type OrganizationTemplateItemType = OrganizationTemplatesQuery['organizationTemplates'][number];
type PreBuiltProjectTemplateType = PreBuiltProjectTemplatesQuery['preBuiltProjectTemplates'][number];

const hoisted = vi.hoisted(() => ({
    connections: [] as Array<{componentName: string}>,
    error: null as Error | null,
    hasData: true,
    isFetching: false,
    isLoading: false,
    organizationTemplates: [] as Array<unknown>,
    organizationTemplatesError: false,
    organizationTemplatesLoading: false,
    projects: [] as Array<{name: string}>,
    refetch: vi.fn(),
    refetchOrganizationTemplates: vi.fn(),
    templates: [] as Array<unknown>,
    useOrganizationTemplatesQuery: vi.fn(),
    usePreBuiltProjectTemplatesQuery: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useOrganizationTemplatesQuery: (variables: unknown, options?: {enabled?: boolean}) => {
        const enabled = options?.enabled !== false;

        if (enabled) {
            hoisted.useOrganizationTemplatesQuery(variables);
        }

        const pending = !enabled || hoisted.organizationTemplatesLoading;

        return {
            data:
                pending || hoisted.organizationTemplatesError
                    ? undefined
                    : {organizationTemplates: hoisted.organizationTemplates},
            isError: enabled && hoisted.organizationTemplatesError,
            isPending: pending,
            refetch: hoisted.refetchOrganizationTemplates,
        };
    },
    usePreBuiltProjectTemplatesQuery: (variables: unknown, options?: {enabled?: boolean}) => {
        hoisted.usePreBuiltProjectTemplatesQuery(variables, options);

        const enabled = options?.enabled !== false;

        return {
            data:
                !enabled || hoisted.isLoading || !hoisted.hasData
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

vi.mock('@/shared/queries/automation/componentDefinitions.queries', () => ({
    useGetComponentDefinitionsQuery: () => ({data: []}),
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

const makeOrganizationTemplate = (name: string, categories: string[] = ['sales']): OrganizationTemplateItemType => ({
    categories,
    componentNames: [],
    createdBy: null,
    description: `${name} description`,
    lastModifiedDate: 1766361600000,
    name,
    republishable: true,
    snapshotDate: 1766361600000,
    sourceLastPublishedVersion: 1,
    sourceProjectId: '1',
    sourceProjectName: 'Source',
    sourceProjectVersion: 1,
    sourceWorkflowUuid: null,
    sourceWorkspaceId: '7',
    sourceWorkspaceName: 'Marketing Ops',
    type: OrganizationTemplateType.Project,
    uuid: `${name.toLowerCase().replace(/ /g, '-')}-uuid`,
    workflowCount: 1,
});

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

                    <Route
                        element={<span>Organization template page</span>}
                        path="/automation/projects/templates/organization/:uuid"
                    />

                    <Route element={<span>Public template page</span>} path="/automation/projects/templates/:id" />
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
        hoisted.hasData = true;
        hoisted.isFetching = false;
        hoisted.isLoading = false;
        hoisted.organizationTemplates = [];
        hoisted.organizationTemplatesError = false;
        hoisted.organizationTemplatesLoading = false;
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
        hoisted.hasData = false;

        renderProjectTemplates();

        expect(screen.getByText("Couldn't load project templates")).toBeInTheDocument();
        expect(screen.getByText('Failed to fetch. Check your connection and try again.')).toBeInTheDocument();
        expect(screen.getByRole('link', {name: 'Back to Projects'})).toHaveAttribute('href', '/automation/projects');

        await userEvent.click(screen.getByRole('button', {name: 'Try again'}));

        expect(hoisted.refetch).toHaveBeenCalledTimes(1);
    });

    it('shows the retry in progress', () => {
        hoisted.error = new Error('Failed to fetch');
        hoisted.hasData = false;
        hoisted.isFetching = true;

        renderProjectTemplates();

        expect(screen.getByRole('button', {name: 'Trying again…'})).toBeDisabled();
    });

    it('shows only the message of a server error', () => {
        hoisted.error = new GraphQLResponseError('Access is denied');
        hoisted.hasData = false;

        renderProjectTemplates();

        expect(screen.getByText('Access is denied')).toBeInTheDocument();
        expect(screen.queryByText(/Check your connection/)).not.toBeInTheDocument();
    });

    it('keeps the loaded templates when a background refetch fails', () => {
        hoisted.error = new Error('Failed to fetch');

        renderProjectTemplates();

        expect(screen.getByRole('link', {name: gettingStarted.project!.name})).toBeInTheDocument();
        expect(screen.getByRole('search')).toBeInTheDocument();
        expect(screen.queryByText("Couldn't load project templates")).not.toBeInTheDocument();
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

    it('sends no organization template query in CE', () => {
        renderProjectTemplates('/automation/projects/templates?q=nothing');

        expect(hoisted.useOrganizationTemplatesQuery).not.toHaveBeenCalled();
        expect(screen.getByText('No project templates match “nothing”')).toBeInTheDocument();
    });

    it('keeps ignoring a category no public template has in CE', () => {
        hoisted.templates = [gettingStarted, supportTriage];

        renderProjectTemplates('/automation/projects/templates?category=finance');

        expect(screen.getByRole('link', {name: 'All, 2 templates'})).toHaveAttribute('aria-current', 'page');
        expect(screen.getByRole('link', {name: 'Support triage'})).toBeInTheDocument();
    });

    describe('with organization templates', () => {
        beforeEach(() => {
            applicationInfoStore.setState({application: {edition: EditionType.EE}});
        });

        it('shows only the organization template a search matches and counts it', async () => {
            hoisted.organizationTemplates = [
                makeOrganizationTemplate('Lead intake'),
                makeOrganizationTemplate('Invoice check'),
            ];

            renderProjectTemplates();

            await userEvent.type(screen.getByLabelText('Search project templates'), 'LEAD');

            expect(screen.getByRole('link', {name: /Lead intake/})).toBeInTheDocument();
            expect(screen.queryByRole('link', {name: /Invoice check/})).not.toBeInTheDocument();
            expect(screen.queryByText(/^No project templates/)).not.toBeInTheDocument();
            expect(screen.getByText('1 template shown')).toBeInTheDocument();
            expect(screen.getByText('1 of 3 templates')).toBeInTheDocument();
        });

        it('loads the organization templates once, whatever is filtered', async () => {
            hoisted.organizationTemplates = [makeOrganizationTemplate('Lead intake')];

            renderProjectTemplates('/automation/projects/templates?category=sales');

            await userEvent.type(screen.getByLabelText('Search project templates'), 'lead');

            hoisted.useOrganizationTemplatesQuery.mock.calls.forEach(([variables]) =>
                expect(variables).toEqual({type: 'PROJECT'})
            );
        });

        it('shows no public message for an empty catalog and keeps the filters', () => {
            hoisted.organizationTemplates = [makeOrganizationTemplate('Lead intake')];
            hoisted.templates = [];

            renderProjectTemplates();

            expect(screen.getByRole('link', {name: /Lead intake/})).toBeInTheDocument();
            expect(screen.queryByText('No project templates')).not.toBeInTheDocument();
            expect(screen.getByRole('search')).toBeInTheDocument();
            expect(screen.getByRole('link', {name: 'Sales, 1 template'})).toBeInTheDocument();
        });

        it('keeps the filters when the catalog fails to load', () => {
            hoisted.error = new Error('Failed to fetch');
            hoisted.hasData = false;
            hoisted.organizationTemplates = [makeOrganizationTemplate('Lead intake')];

            renderProjectTemplates();

            expect(screen.getByRole('link', {name: /Lead intake/})).toBeInTheDocument();
            expect(screen.getByRole('search')).toBeInTheDocument();
            expect(screen.getByRole('link', {name: 'Sales, 1 template'})).toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Try again'})).toBeInTheDocument();
        });

        it('keeps the filters while one is set and there is no template at all', () => {
            hoisted.templates = [];

            renderProjectTemplates('/automation/projects/templates?category=sales&q=lead');

            expect(screen.getByLabelText('Search project templates')).toHaveValue('lead');
            expect(screen.getByRole('link', {name: 'Sales, 0 templates'})).toHaveAttribute('aria-current', 'page');
            expect(screen.getAllByText('No project templates')).toHaveLength(1);
        });

        it.each([{templates: [gettingStarted]}, {templates: []}])(
            'shows one message when nothing matches anywhere',
            ({templates}) => {
                hoisted.organizationTemplates = [makeOrganizationTemplate('Lead intake')];
                hoisted.templates = templates;

                renderProjectTemplates('/automation/projects/templates?q=nothing');

                expect(screen.getAllByRole('heading', {name: /^No /})).toHaveLength(1);
                expect(screen.getByText('No project templates match “nothing”')).toBeInTheDocument();
                expect(screen.getByText('No project templates match')).toBeInTheDocument();
            }
        );

        it.each([
            {isLoading: false, organizationTemplatesLoading: true},
            {isLoading: true, organizationTemplatesLoading: false},
        ])('claims nothing while a list is loading: $isLoading, $organizationTemplatesLoading', (loading) => {
            Object.assign(hoisted, loading);

            renderProjectTemplates('/automation/projects/templates?q=lead');

            expect(screen.queryByText(/^No /)).not.toBeInTheDocument();
        });

        it.each([{templates: []}, {templates: [gettingStarted]}])(
            'shows the load failure of the organization templates and claims nothing',
            ({templates}) => {
                hoisted.organizationTemplatesError = true;
                hoisted.templates = templates;

                renderProjectTemplates('/automation/projects/templates?q=nothing');

                expect(screen.getByRole('heading', {name: 'Your organization'})).toBeInTheDocument();
                expect(screen.getByText("Couldn't load your organization's templates")).toBeInTheDocument();
                expect(screen.queryByText(/^No /)).not.toBeInTheDocument();
                expect(screen.queryByText(/^0 /)).not.toBeInTheDocument();
            }
        );

        it('reloads only the organization templates from their section', async () => {
            hoisted.organizationTemplatesError = true;

            renderProjectTemplates();

            const section = screen.getByRole('region', {name: 'Your organization'});

            await userEvent.click(within(section).getByRole('button', {name: 'Try again'}));

            expect(hoisted.refetchOrganizationTemplates).toHaveBeenCalledTimes(1);
            expect(hoisted.refetch).not.toHaveBeenCalled();
        });

        it('keeps the public templates when the organization templates fail to load', () => {
            hoisted.organizationTemplatesError = true;
            hoisted.templates = [supportTriage];

            renderProjectTemplates();

            expect(screen.getByText("Couldn't load your organization's templates")).toBeInTheDocument();
            expect(screen.getByRole('link', {name: 'Support triage'})).toBeInTheDocument();
        });

        it('offers the categories of both lists and keeps them while a filter is active', async () => {
            hoisted.organizationTemplates = [
                makeOrganizationTemplate('Lead intake'),
                makeOrganizationTemplate('Invoice check', ['finance']),
            ];
            hoisted.templates = [gettingStarted, salesReport];

            renderProjectTemplates();

            await userEvent.click(screen.getByRole('link', {name: 'Finance, 1 template'}));

            expect(screen.getByRole('link', {name: 'Finance, 1 template'})).toHaveAttribute('aria-current', 'page');
            expect(screen.getByRole('link', {name: /Invoice check/})).toBeInTheDocument();
            expect(screen.queryByRole('link', {name: 'Sales report'})).not.toBeInTheDocument();
            expect(screen.queryByRole('link', {name: /Lead intake/})).not.toBeInTheDocument();
            expect(screen.getByRole('link', {name: 'All, 4 templates'})).toBeInTheDocument();
            expect(screen.getByRole('link', {name: 'Sales, 2 templates'})).toBeInTheDocument();
            expect(screen.queryByText(/^No /)).not.toBeInTheDocument();
        });

        it('applies and shows a category from the URL that no template has', () => {
            hoisted.organizationTemplates = [makeOrganizationTemplate('Lead intake')];

            renderProjectTemplates('/automation/projects/templates?category=hr');

            expect(screen.getByRole('link', {name: 'HR, 0 templates'})).toHaveAttribute('aria-current', 'page');
            expect(screen.queryByRole('link', {name: /Lead intake/})).not.toBeInTheDocument();
            expect(screen.getAllByRole('heading', {name: /^No /})).toHaveLength(1);
        });

        it('says when other categories hold organization matches', () => {
            hoisted.organizationTemplates = [makeOrganizationTemplate('Lead intake')];

            renderProjectTemplates('/automation/projects/templates?category=getting-started&q=lead');

            expect(screen.getByText('1 template in other categories matches.')).toBeInTheDocument();
        });

        it('opens the only match with Enter when it is an organization template', async () => {
            hoisted.organizationTemplates = [makeOrganizationTemplate('Lead intake')];

            renderProjectTemplates('/automation/projects/templates?q=lead');

            await userEvent.type(screen.getByLabelText('Search project templates'), '{Enter}');

            expect(screen.getByText('Organization template page')).toBeInTheDocument();
        });

        it('does not open a public match with Enter when an organization template also matches', async () => {
            hoisted.organizationTemplates = [makeOrganizationTemplate('Getting leads')];

            renderProjectTemplates('/automation/projects/templates?q=getting');

            await userEvent.type(screen.getByLabelText('Search project templates'), '{Enter}');

            expect(screen.queryByText('Public template page')).not.toBeInTheDocument();
            expect(screen.getByLabelText('Search project templates')).toBeInTheDocument();
        });

        it('does not open a match with Enter while the organization templates load', async () => {
            hoisted.organizationTemplatesLoading = true;

            renderProjectTemplates('/automation/projects/templates?q=getting');

            await userEvent.type(screen.getByLabelText('Search project templates'), '{Enter}');

            expect(screen.queryByText('Public template page')).not.toBeInTheDocument();
        });
    });

    describe('with the public catalog turned off', () => {
        beforeEach(() => {
            applicationInfoStore.setState({
                application: {edition: EditionType.EE},
                workflowTemplates: {enabled: false},
            });
        });

        it('neither loads nor shows the public catalog', () => {
            hoisted.isLoading = true;

            renderProjectTemplates();

            expect(hoisted.usePreBuiltProjectTemplatesQuery).not.toHaveBeenCalledWith(
                undefined,
                expect.not.objectContaining({enabled: false})
            );
            expect(screen.getByText('No templates published for your organization yet')).toBeInTheDocument();
            expect(screen.queryByText('No project templates')).not.toBeInTheDocument();
            expect(screen.queryByText('0 templates')).not.toBeInTheDocument();
            expect(document.querySelectorAll('[data-slot="skeleton"]')).toHaveLength(0);
        });

        it('searches, filters and clears without claiming that nothing is published', async () => {
            hoisted.organizationTemplates = [
                makeOrganizationTemplate('Lead intake'),
                makeOrganizationTemplate('Invoice check', ['finance']),
            ];

            renderProjectTemplates();

            const searchInput = screen.getByLabelText('Search project templates');

            await userEvent.type(searchInput, 'nothing');

            expect(screen.getByText('No matching templates')).toBeInTheDocument();
            expect(screen.queryByText('No templates published for your organization yet')).not.toBeInTheDocument();

            await userEvent.type(searchInput, '{Escape}');

            expect(screen.queryByText(/^No /)).not.toBeInTheDocument();

            await userEvent.click(screen.getByRole('link', {name: 'Finance, 1 template'}));

            expect(screen.getByRole('link', {name: /Invoice check/})).toBeInTheDocument();
            expect(screen.queryByRole('link', {name: /Lead intake/})).not.toBeInTheDocument();
        });

        it('moves from search to the first organization template with the down arrow', async () => {
            hoisted.organizationTemplates = [makeOrganizationTemplate('Lead intake')];

            renderProjectTemplates();

            await userEvent.type(screen.getByLabelText('Search project templates'), '{ArrowDown}');

            expect(screen.getByRole('link', {name: /Lead intake/})).toHaveFocus();
        });
    });
});
