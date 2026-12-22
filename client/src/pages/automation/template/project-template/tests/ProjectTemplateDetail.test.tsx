import {TemplateSource} from '@/shared/middleware/graphql';
import {GraphQLResponseError} from '@/shared/middleware/graphqlFetcher';
import {act, render, screen, userEvent} from '@/shared/util/test-utils';
import {MemoryRouter, Route, Routes} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import ProjectTemplateDetail from '../ProjectTemplateDetail';

const hoisted = vi.hoisted(() => ({
    completeImport: () => {},
    connections: [] as Array<{componentName: string}>,
    currentWorkspaceName: 'Marketing Ops' as string | undefined,
    error: null as Error | null,
    getWorkspaceConnections: vi.fn(),
    importPending: false,
    importProjectTemplateMutate: vi.fn(),
    importSucceeded: false,
    isFetching: false,
    isLoading: false,
    isPending: false,
    isTenantAdmin: true,
    projectTemplate: null as unknown,
    projects: [] as Array<{name: string}>,
    refetch: vi.fn(),
    toast: vi.fn(),
    useProjectTemplateQuery: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useImportProjectTemplateMutation: (options: {onSuccess: (data: {importProjectTemplate: string}) => void}) => {
        hoisted.completeImport = () => options.onSuccess({importProjectTemplate: '42'});

        return {
            isPending: hoisted.importPending,
            isSuccess: hoisted.importSucceeded,
            mutate: hoisted.importProjectTemplateMutate,
        };
    },
    useProjectTemplateQuery: (variables: unknown, options: unknown) => {
        hoisted.useProjectTemplateQuery(variables, options);

        return {
            data: hoisted.projectTemplate ? {projectTemplate: hoisted.projectTemplate} : undefined,
            error: hoisted.error,
            isError: hoisted.error != null,
            isFetching: hoisted.isFetching,
            isLoading: hoisted.isLoading,
            isPending: hoisted.isPending,
            refetch: hoisted.refetch,
        };
    },
}));

vi.mock('sonner', () => ({
    toast: hoisted.toast,
}));

vi.mock('@/shared/hooks/useIsTenantAdmin', () => ({
    useIsTenantAdmin: () => hoisted.isTenantAdmin,
}));

vi.mock('@/shared/hooks/useAnalytics', () => ({
    useAnalytics: () => ({
        captureProjectCreatedFromTemplate: vi.fn(),
        captureProjectWorkflowCreatedFromTemplate: vi.fn(),
    }),
}));

vi.mock('@/shared/queries/automation/workspaces.queries', () => ({
    useGetUserWorkspacesQuery: () => ({data: [{id: 7, name: hoisted.currentWorkspaceName}]}),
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
    contents: [] as Array<{count: number; directory: string}>,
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
                <Route
                    element={<ProjectTemplateDetail source={TemplateSource.Prebuilt} />}
                    path="/automation/projects/templates/:id"
                />
            </Routes>
        </MemoryRouter>
    );

const renderOrganizationProjectTemplateDetail = () =>
    render(
        <MemoryRouter initialEntries={['/automation/projects/templates/organization/template-uuid']}>
            <Routes>
                <Route
                    element={<ProjectTemplateDetail source={TemplateSource.Organization} />}
                    path="/automation/projects/templates/organization/:uuid"
                />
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
        hoisted.importSucceeded = false;
        hoisted.isFetching = false;
        hoisted.isLoading = false;
        hoisted.isPending = false;
        hoisted.isTenantAdmin = true;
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

        expect(hoisted.importProjectTemplateMutate).toHaveBeenCalledWith({
            id: 'template-1',
            source: TemplateSource.Prebuilt,
            workspaceId: '7',
        });
    });

    it('locks the import button while the import runs', () => {
        hoisted.importPending = true;

        renderProjectTemplateDetail();

        expect(screen.getByRole('button', {name: 'Importing 2 workflows…'})).toBeDisabled();
    });

    it('keeps the import button locked after the import until the page is left', () => {
        hoisted.importSucceeded = true;

        renderProjectTemplateDetail();

        expect(screen.getByRole('button', {name: 'Importing 2 workflows…'})).toBeDisabled();
    });

    it('does not count workflows while a template without any is imported', () => {
        hoisted.importPending = true;
        hoisted.projectTemplate = {
            ...makeProjectTemplate(),
            contents: [{count: 1, directory: 'agents'}],
            workflows: [],
        };

        renderOrganizationProjectTemplateDetail();

        expect(screen.getByRole('button', {name: 'Importing…'})).toBeDisabled();
    });

    it('asks for an organization admin when another user opens a template with workflows', () => {
        hoisted.isTenantAdmin = false;

        renderProjectTemplateDetail();

        expect(screen.getByRole('button', {name: 'Import now'})).toBeDisabled();
        expect(screen.getByText('Importing this template currently needs an organization admin.')).toBeInTheDocument();
    });

    it.each([
        {directory: 'agents', disabled: false},
        {directory: 'data-syncs', disabled: true},
    ])('disables the import of a template with only $directory for other users: $disabled', ({directory, disabled}) => {
        hoisted.isTenantAdmin = false;
        hoisted.projectTemplate = {...makeProjectTemplate(), contents: [{count: 1, directory}], workflows: []};

        renderOrganizationProjectTemplateDetail();

        expect(screen.getByRole('button', {name: 'Import now'}).hasAttribute('disabled')).toBe(disabled);
        expect(screen.queryAllByText('Importing this template currently needs an organization admin.')).toHaveLength(
            disabled ? 1 : 0
        );
    });

    it('asks an organization admin for nothing', () => {
        renderProjectTemplateDetail();

        expect(screen.getByRole('button', {name: 'Import now'})).toBeEnabled();
        expect(screen.queryByText(/organization admin/)).not.toBeInTheDocument();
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

    it.each([
        {isLoading: true, state: 'loading'},
        {isLoading: false, state: 'paused offline'},
    ])('announces that the template is loading while the query is $state', ({isLoading}) => {
        hoisted.isLoading = isLoading;
        hoisted.isPending = true;
        hoisted.projectTemplate = null;

        renderProjectTemplateDetail();

        expect(screen.getByRole('status')).toHaveTextContent('Loading template');
        expect(screen.queryByText('Template not found')).not.toBeInTheDocument();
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
                    <Route
                        element={<ProjectTemplateDetail source={TemplateSource.Prebuilt} />}
                        path="/automation/projects/templates/:id"
                    />
                </Routes>
            </MemoryRouter>
        );

        expect(screen.getByRole('tab', {name: 'First Workflow'})).toHaveAttribute('aria-selected', 'true');
        expect(screen.getByRole('tab', {name: 'First Workflow'})).toHaveAttribute('tabindex', '0');
        expect(screen.getByTestId('workflow-preview')).toHaveTextContent('First Workflow: Get a quote');
    });

    it('loads and imports an organization template by its uuid', async () => {
        renderOrganizationProjectTemplateDetail();

        expect(hoisted.useProjectTemplateQuery).toHaveBeenCalledWith(
            {id: 'template-uuid', source: 'ORGANIZATION'},
            {retry: expect.any(Function)}
        );

        await userEvent.click(screen.getByRole('button', {name: 'Import now'}));

        expect(hoisted.importProjectTemplateMutate).toHaveBeenCalledWith({
            id: 'template-uuid',
            source: 'ORGANIZATION',
            workspaceId: '7',
        });
    });

    it.each([
        {count: 1, directory: 'agents', label: '1 agent'},
        {count: 2, directory: 'agents', label: '2 agents'},
        {count: 1, directory: 'data-syncs', label: '1 data sync'},
        {count: 3, directory: 'data-syncs', label: '3 data syncs'},
        {count: 2, directory: 'custom-content-files', label: '2 custom content files'},
    ])('says that an organization template also creates $label', ({count, directory, label}) => {
        hoisted.projectTemplate = {...makeProjectTemplate(), contents: [{count, directory}]};

        renderOrganizationProjectTemplateDetail();

        expect(screen.getByText(`Also creates: ${label}`)).toBeInTheDocument();
        expect(screen.queryByText(/^This project is a code workflow/)).not.toBeInTheDocument();
        expect(screen.queryAllByText(/^Data syncs were taken/)).toHaveLength(directory === 'data-syncs' ? 1 : 0);
    });

    it('explains which version the data syncs of an organization template come from', () => {
        hoisted.projectTemplate = {
            ...makeProjectTemplate(),
            contents: [
                {count: 1, directory: 'agents'},
                {count: 3, directory: 'data-syncs'},
            ],
        };

        renderOrganizationProjectTemplateDetail();

        expect(screen.getByText('Also creates: 1 agent')).toBeInTheDocument();
        expect(screen.getByText('Also creates: 3 data syncs')).toBeInTheDocument();
        expect(
            screen.getByText(
                "Data syncs were taken when the template was published, not from the project's published version."
            )
        ).toBeInTheDocument();
    });

    it('does not list the extra content of a public template', () => {
        hoisted.projectTemplate = {...makeProjectTemplate(), contents: [{count: 2, directory: 'agents'}]};

        renderProjectTemplateDetail();

        expect(screen.queryByText(/^Also creates/)).not.toBeInTheDocument();
    });

    it('says that an organization template of a code workflow is imported from its source', () => {
        const projectTemplate = makeProjectTemplate();

        projectTemplate.workflows[1].workflow.tasks[0].type = 'codeWorkflow/v1/perform';

        hoisted.projectTemplate = projectTemplate;

        renderOrganizationProjectTemplateDetail();

        expect(
            screen.getByText('This project is a code workflow: importing creates the project from its source only.')
        ).toBeInTheDocument();
    });

    it('confirms an imported organization template by the name of the template', () => {
        renderOrganizationProjectTemplateDetail();

        act(() => hoisted.completeImport());

        expect(hoisted.toast).toHaveBeenCalledWith('Project "Getting started" created with 2 workflows.');
    });

    it('does not name the created project after an organization template of a code workflow', () => {
        const projectTemplate = makeProjectTemplate();

        projectTemplate.workflows[1].workflow.tasks[0].type = 'codeWorkflow/v1/perform';

        hoisted.projectTemplate = projectTemplate;
        hoisted.projects = [{name: 'Getting started'}];

        renderOrganizationProjectTemplateDetail();

        expect(screen.queryByText(/named “Getting started”/)).not.toBeInTheDocument();

        act(() => hoisted.completeImport());

        expect(hoisted.toast).toHaveBeenCalledWith('Project created with 2 workflows.');
    });

    it.each([
        {extensions: {classification: 'NOT_FOUND'}},
        {extensions: {classification: 'BAD_REQUEST', errorCode: 'error.project.115'}},
    ])('says an organization template was not found for $extensions', ({extensions}) => {
        hoisted.error = new GraphQLResponseError('Organization template id=template-uuid not found', extensions);
        hoisted.projectTemplate = null;

        renderOrganizationProjectTemplateDetail();

        expect(screen.getByText('Template not found')).toBeInTheDocument();
        expect(screen.getByText('It may have been unpublished.')).toBeInTheDocument();
        expect(screen.queryByText(/Check your connection/)).not.toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Try again'})).not.toBeInTheDocument();
        expect(screen.getByRole('link', {name: 'Back to project templates'})).toBeInTheDocument();
    });

    it('replaces an organization template already shown once it is unpublished', () => {
        hoisted.error = new GraphQLResponseError('Not found', {errorCode: 'error.project.115'});

        renderOrganizationProjectTemplateDetail();

        expect(screen.getByText('Template not found')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Import now'})).not.toBeInTheDocument();
    });

    it('offers a retry when an organization template fails to load for another reason', () => {
        hoisted.error = new GraphQLResponseError('Server error', {classification: 'INTERNAL_ERROR'});
        hoisted.projectTemplate = null;

        renderOrganizationProjectTemplateDetail();

        expect(screen.getByText("Couldn't load this template")).toBeInTheDocument();
        expect(screen.getByText('Server error')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Try again'})).toBeInTheDocument();
    });

    it('does not retry a missing organization template and retries another error once', () => {
        renderOrganizationProjectTemplateDetail();

        const {retry} = hoisted.useProjectTemplateQuery.mock.calls[0][1];

        expect(retry(0, new GraphQLResponseError('Not found', {errorCode: 'error.project.115'}))).toBe(false);
        expect(retry(0, new Error('Failed to fetch'))).toBe(true);
        expect(retry(1, new Error('Failed to fetch'))).toBe(false);
    });
});
