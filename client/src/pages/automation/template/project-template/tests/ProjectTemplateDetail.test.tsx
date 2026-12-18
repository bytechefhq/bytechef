import {render, screen, userEvent} from '@/shared/util/test-utils';
import {MemoryRouter, Route, Routes} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import ProjectTemplateDetail from '../ProjectTemplateDetail';

const hoisted = vi.hoisted(() => ({
    connections: [] as Array<{componentName: string}>,
    currentWorkspaceName: 'Marketing Ops' as string | undefined,
    error: null as Error | null,
    getWorkspaceConnections: vi.fn(),
    importPending: false,
    importProjectTemplate: vi.fn(),
    isFetching: false,
    isLoading: false,
    projectTemplate: null as unknown,
    projects: [] as Array<{name: string}>,
    refetch: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', () => ({
    useProjectTemplateQuery: () => ({
        data: hoisted.projectTemplate ? {projectTemplate: hoisted.projectTemplate} : undefined,
        error: hoisted.error,
        isError: hoisted.error != null,
        isFetching: hoisted.isFetching,
        isLoading: hoisted.isLoading,
        refetch: hoisted.refetch,
    }),
}));

vi.mock('@/pages/automation/template/project-template/hooks/useProjectTemplateImport', () => ({
    useProjectTemplateImport: () => ({
        currentWorkspaceName: hoisted.currentWorkspaceName,
        importPending: hoisted.importPending,
        importProjectTemplate: hoisted.importProjectTemplate,
    }),
}));

vi.mock('@/shared/queries/automation/componentDefinitions.queries', () => ({
    useGetComponentDefinitionsQuery: () => ({
        data: [
            {icon: 'schedule.svg', name: 'schedule', title: 'Schedule'},
            {icon: 'manual.svg', name: 'manual', title: 'Manual'},
        ],
    }),
}));

vi.mock('@/shared/queries/automation/connections.queries', () => ({
    useGetWorkspaceConnectionsQuery: (request: unknown, enabled?: boolean) => {
        hoisted.getWorkspaceConnections(request, enabled);

        return {data: enabled ? hoisted.connections : undefined};
    },
}));

vi.mock('@/shared/queries/automation/projects.queries', () => ({
    useGetWorkspaceProjectsQuery: () => ({data: hoisted.projects}),
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: (selector: (state: {currentWorkspaceId: number}) => unknown) =>
        selector({currentWorkspaceId: 7}),
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: (
        selector: (state: {currentEnvironmentId: number; environments: Array<{id: number; name: string}>}) => unknown
    ) => selector({currentEnvironmentId: 1, environments: [{id: 1, name: 'Development'}]}),
}));

vi.mock('@/components/LazyLoadSVG/LazyLoadSVG', () => ({
    default: ({src}: {src: string}) => <span data-src={src} />,
}));

vi.mock('@/pages/automation/template/components/WorkflowTemplatePreview', () => ({
    default: ({workflow}: {workflow: {label: string; tasks: Array<{label?: string}>}}) => (
        <div data-testid="workflow-preview">
            {workflow.label}: {workflow.tasks.map((task) => task.label).join(', ')}
        </div>
    ),
}));

const makeComponent = (name: string, title: string, authorizationRequired?: boolean) => ({
    connection: authorizationRequired === undefined ? null : {authorizationRequired, componentName: name, version: 1},
    icon: `${name}.svg`,
    name,
    title,
    version: 1,
});

const makeProjectTemplate = (components = [makeComponent('httpClient', 'HTTP Client', false)]) => ({
    authorName: 'Ada Lovelace',
    components: [
        {key: 'workflow-1', value: components},
        {key: 'workflow-2', value: [makeComponent('logger', 'Logger')]},
    ],
    description: 'Learn ByteChef one workflow at a time.',
    project: {name: 'Getting started'},
    projectVersion: 1,
    publicUrl: null,
    workflows: [
        {
            description: 'Fetch a quote and log it.',
            id: 'workflow-1',
            label: 'First Workflow',
            workflow: {
                description: null,
                label: 'First Workflow',
                tasks: [{description: null, label: 'Get a quote', name: 'httpClient_1', node: null, type: 'x'}],
                triggers: [],
            },
        },
        {
            description: 'Runs on its own.',
            id: 'workflow-2',
            label: 'Second Workflow',
            workflow: {
                description: null,
                label: 'Second Workflow',
                tasks: [
                    {description: null, label: 'Log it', name: 'logger_1', node: null, type: 'x'},
                    {description: null, label: 'Log again', name: 'logger_2', node: null, type: 'x'},
                ],
                triggers: [{description: null, label: null, name: 'trigger_1', type: 'schedule/v1/interval'}],
            },
        },
    ],
});

const renderProjectTemplateDetail = (state?: {templatesSearch: string}) =>
    render(
        <MemoryRouter initialEntries={[{pathname: '/automation/projects/templates/template-1', state}]}>
            <Routes>
                <Route element={<ProjectTemplateDetail />} path="/automation/projects/templates/:id" />
            </Routes>
        </MemoryRouter>
    );

describe('ProjectTemplateDetail', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        hoisted.connections = [];
        hoisted.currentWorkspaceName = 'Marketing Ops';
        hoisted.error = null;
        hoisted.importPending = false;
        hoisted.isFetching = false;
        hoisted.isLoading = false;
        hoisted.projectTemplate = makeProjectTemplate();
        hoisted.projects = [];
    });

    it('names the template, its size, its author and the workspace it imports into', () => {
        renderProjectTemplateDetail();

        expect(screen.getByRole('heading', {level: 1, name: 'Getting started'})).toBeInTheDocument();
        expect(screen.getByText('2 workflows · by Ada Lovelace')).toBeInTheDocument();
        expect(screen.getByText('Marketing Ops')).toBeInTheDocument();
    });

    it('imports the template when Import now is clicked', async () => {
        renderProjectTemplateDetail();

        await userEvent.click(screen.getByRole('button', {name: 'Import now'}));

        expect(hoisted.importProjectTemplate).toHaveBeenCalledTimes(1);
    });

    it('locks the import button while the import runs', () => {
        hoisted.importPending = true;

        renderProjectTemplateDetail();

        expect(screen.getByRole('button', {name: 'Importing 2 workflows…'})).toBeDisabled();
    });

    it('previews the first workflow and labels its trigger and step count', () => {
        renderProjectTemplateDetail();

        expect(screen.getByTestId('workflow-preview')).toHaveTextContent('First Workflow: Get a quote');
        expect(screen.getByRole('tab', {name: /First Workflow/})).toHaveAttribute('aria-selected', 'true');
        expect(screen.getByText(/Manual trigger · 1 step/)).toBeInTheDocument();
    });

    it('previews the workflow the user selects', async () => {
        renderProjectTemplateDetail();

        await userEvent.click(screen.getByRole('tab', {name: /Second Workflow/}));

        expect(screen.getByTestId('workflow-preview')).toHaveTextContent('Second Workflow: Log it, Log again');
        expect(screen.getByText(/Schedule trigger · 2 steps/)).toBeInTheDocument();
    });

    it('counts nested steps once, also when the server lists them at the top level', () => {
        const projectTemplate = makeProjectTemplate();

        const logStep = {description: null, label: 'Log it', name: 'logger_1', node: null, type: 'logger/v1/info'};

        hoisted.projectTemplate = {
            ...projectTemplate,
            workflows: [
                {
                    ...projectTemplate.workflows[0],
                    workflow: {
                        description: null,
                        label: 'First Workflow',
                        tasks: [
                            {
                                description: null,
                                label: null,
                                name: 'condition_1',
                                node: null,
                                parameters: {
                                    caseFalse: [{name: 'logger_2', type: 'logger/v1/info'}],
                                    caseTrue: [logStep],
                                },
                                type: 'condition/v1',
                            },
                            logStep,
                        ],
                        triggers: [],
                    },
                },
            ],
        };

        renderProjectTemplateDetail();

        expect(screen.getByText(/Manual trigger · 3 steps/)).toBeInTheDocument();
    });

    it('moves focus with the arrow keys and opens a workflow with Enter', async () => {
        renderProjectTemplateDetail();

        screen.getByRole('tab', {name: 'First Workflow'}).focus();

        await userEvent.keyboard('{ArrowDown}');

        const secondTab = screen.getByRole('tab', {name: 'Second Workflow'});

        expect(secondTab).toHaveFocus();
        expect(secondTab).toHaveAttribute('aria-selected', 'false');
        expect(screen.getByTestId('workflow-preview')).toHaveTextContent('First Workflow:');

        await userEvent.keyboard('{Enter}');

        expect(secondTab).toHaveAttribute('aria-selected', 'true');
        expect(screen.getByTestId('workflow-preview')).toHaveTextContent('Second Workflow:');
    });

    it('names each workflow tab by its label and describes it with its description', () => {
        renderProjectTemplateDetail();

        expect(screen.getByRole('tab', {name: 'First Workflow'})).toHaveAccessibleDescription(
            'Fetch a quote and log it.'
        );
    });

    it('announces that the template is loading', () => {
        hoisted.isLoading = true;

        renderProjectTemplateDetail();

        expect(screen.getByRole('status')).toHaveTextContent('Loading template');
    });

    it('says no connections are needed when every connection is optional, without loading connections', () => {
        renderProjectTemplateDetail();

        expect(screen.getByText('No connections needed')).toBeInTheDocument();
        expect(hoisted.getWorkspaceConnections).toHaveBeenLastCalledWith(expect.anything(), false);
    });

    it('lists a required connection with how many the workspace already has', () => {
        hoisted.connections = [{componentName: 'slack'}, {componentName: 'slack'}];
        hoisted.projectTemplate = makeProjectTemplate([makeComponent('slack', 'Slack', true)]);

        renderProjectTemplateDetail();

        expect(screen.getByText('Slack')).toBeInTheDocument();
        expect(screen.getByText('2 connections in Development')).toBeInTheDocument();
        expect(screen.queryByText('No connections needed')).not.toBeInTheDocument();
    });

    it('says a required connection still has to be set up when none exists', () => {
        hoisted.projectTemplate = makeProjectTemplate([makeComponent('jira', 'Jira', true)]);

        renderProjectTemplateDetail();

        expect(screen.getByText('Not connected yet · set it up after import')).toBeInTheDocument();
    });

    it('warns that projects with the same name already exist', () => {
        hoisted.projects = [{name: 'Getting started'}, {name: 'Getting started'}, {name: 'Other'}];

        renderProjectTemplateDetail();

        expect(screen.getByText('You already have 2 projects named “Getting started”')).toBeInTheDocument();
    });

    it('returns to the gallery with the filters it was opened from', () => {
        renderProjectTemplateDetail({templatesSearch: '?category=sales'});

        expect(screen.getByRole('link', {name: 'Project templates'})).toHaveAttribute(
            'href',
            '/automation/projects/templates?category=sales'
        );
    });

    it('offers a retry when the template fails to load', async () => {
        hoisted.error = new Error('Failed to fetch');
        hoisted.projectTemplate = null;

        renderProjectTemplateDetail();

        expect(screen.getByText("Couldn't load this template")).toBeInTheDocument();
        expect(screen.getByText('Failed to fetch. Check your connection and try again.')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Try again'}));

        expect(hoisted.refetch).toHaveBeenCalledTimes(1);
    });

    it('shows the retry in progress while the template reloads', () => {
        hoisted.error = new Error('Failed to fetch');
        hoisted.isFetching = true;
        hoisted.projectTemplate = null;

        renderProjectTemplateDetail();

        expect(screen.getByRole('button', {name: 'Trying again…'})).toBeDisabled();
    });

    it('says the template was not found when the server returns none', () => {
        hoisted.projectTemplate = null;

        renderProjectTemplateDetail();

        expect(screen.getByText('Template not found')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Try again'})).not.toBeInTheDocument();
    });

    it('keeps the loaded template on screen when a background refetch fails', () => {
        hoisted.error = new Error('Failed to fetch');

        renderProjectTemplateDetail();

        expect(screen.getByRole('heading', {level: 1, name: 'Getting started'})).toBeInTheDocument();
        expect(screen.queryByText("Couldn't load this template")).not.toBeInTheDocument();
    });

    it('falls back to the first workflow when the selected one is no longer in the template', async () => {
        const {rerender} = renderProjectTemplateDetail();

        await userEvent.click(screen.getByRole('tab', {name: 'Second Workflow'}));

        const refetchedTemplate = makeProjectTemplate() as {workflows: Array<{id: string}>};

        refetchedTemplate.workflows = refetchedTemplate.workflows.map((workflow) => ({
            ...workflow,
            id: `${workflow.id}-refetched`,
        }));
        hoisted.projectTemplate = refetchedTemplate;

        rerender(
            <MemoryRouter initialEntries={['/automation/projects/templates/template-1']}>
                <Routes>
                    <Route element={<ProjectTemplateDetail />} path="/automation/projects/templates/:id" />
                </Routes>
            </MemoryRouter>
        );

        expect(screen.getByRole('tab', {name: 'First Workflow'})).toHaveAttribute('aria-selected', 'true');
        expect(screen.getByRole('tab', {name: 'First Workflow'})).toHaveAttribute('tabindex', '0');
        expect(screen.getByTestId('workflow-preview')).toHaveTextContent('First Workflow: Get a quote');
    });
});
