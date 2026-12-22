import {TemplateSource} from '@/shared/middleware/graphql';
import {GraphQLResponseError} from '@/shared/middleware/graphqlFetcher';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import ProjectTemplate from '../ProjectTemplate';

const hoisted = vi.hoisted(() => ({
    captureProjectCreatedFromTemplate: vi.fn(),
    captureProjectWorkflowCreatedFromTemplate: vi.fn(),
    contents: [] as Array<{count: number; directory: string}>,
    isPending: false,
    isTenantAdmin: true,
    mutate: vi.fn(),
    navigate: vi.fn(),
    queryResult: undefined as Record<string, unknown> | undefined,
    toast: vi.fn(),
    useProjectTemplateQuery: vi.fn(),
    workflowCount: 2,
    workspaces: [{id: 7, name: 'Marketing Ops'}] as Array<{id: number; name: string}> | undefined,
}));

vi.mock('react-router-dom', async () => {
    const actual = await vi.importActual<typeof import('react-router-dom')>('react-router-dom');

    return {
        ...actual,
        useNavigate: () => hoisted.navigate,
        useParams: () => ({id: 'template-1'}),
    };
});

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: (selector: (state: {currentWorkspaceId: number}) => unknown) =>
        selector({currentWorkspaceId: 7}),
}));

vi.mock('@/shared/stores/useAuthenticationStore', () => ({
    useAuthenticationStore: (selector: (state: {account: {id: number}}) => unknown) => selector({account: {id: 3}}),
}));

vi.mock('@/shared/queries/automation/workspaces.queries', () => ({
    useGetUserWorkspacesQuery: () => ({data: hoisted.workspaces}),
}));

vi.mock('sonner', () => ({toast: hoisted.toast}));

vi.mock('@/pages/automation/template/components/WorkflowTemplatePreview', () => ({
    default: ({workflow}: {workflow: {label: string; tasks: Array<{label?: string}>}}) => (
        <div data-testid="workflow-preview">
            {workflow.label}: {workflow.tasks.map((task) => task.label).join(', ')}
        </div>
    ),
}));

vi.mock('@/shared/hooks/useIsTenantAdmin', () => ({
    useIsTenantAdmin: () => hoisted.isTenantAdmin,
}));

vi.mock('@/shared/hooks/useAnalytics', () => ({
    useAnalytics: () => ({
        captureProjectCreatedFromTemplate: hoisted.captureProjectCreatedFromTemplate,
        captureProjectWorkflowCreatedFromTemplate: hoisted.captureProjectWorkflowCreatedFromTemplate,
    }),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useImportProjectTemplateMutation: (options: {onSuccess: (data: {importProjectTemplate: string}) => void}) => ({
        isPending: hoisted.isPending,
        mutate: hoisted.mutate.mockImplementation(() => options.onSuccess({importProjectTemplate: '42'})),
    }),
    useProjectTemplateQuery: hoisted.useProjectTemplateQuery.mockImplementation(
        () =>
            hoisted.queryResult ?? {
                data: {
                    projectTemplate: {
                        components: [
                            {key: 'workflow-1', value: []},
                            {key: 'workflow-2', value: []},
                        ],
                        contents: hoisted.contents,
                        description: 'Template description',
                        project: {name: 'Template Project'},
                        workflows: [
                            {
                                id: 'workflow-1',
                                label: 'First Workflow',
                                workflow: {
                                    description: null,
                                    label: 'First Workflow',
                                    tasks: [
                                        {
                                            description: null,
                                            label: 'Log it',
                                            name: 'logger_1',
                                            node: null,
                                            type: 'logger/v1/info',
                                        },
                                    ],
                                    triggers: [],
                                },
                            },
                            {
                                id: 'workflow-2',
                                label: 'Second Workflow',
                                workflow: {description: null, label: 'Second Workflow', tasks: [], triggers: []},
                            },
                        ].slice(0, hoisted.workflowCount),
                    },
                },
            }
    ),
}));

const renderProjectTemplate = (source = TemplateSource.Prebuilt) =>
    render(
        <MemoryRouter>
            <ProjectTemplate source={source} />
        </MemoryRouter>
    );

describe('ProjectTemplate', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        hoisted.contents = [];
        hoisted.isPending = false;
        hoisted.isTenantAdmin = true;
        hoisted.queryResult = undefined;
        hoisted.workflowCount = 2;
        hoisted.workspaces = [{id: 7, name: 'Marketing Ops'}];
    });

    it.each([{source: TemplateSource.Prebuilt}, {source: TemplateSource.Shared}])(
        'should import a $source template into the current workspace',
        async ({source}) => {
            renderProjectTemplate(source);

            expect(hoisted.useProjectTemplateQuery).toHaveBeenCalledWith({id: 'template-1', source});

            await userEvent.click(screen.getByRole('button', {name: 'Import now'}));

            expect(hoisted.mutate).toHaveBeenCalledWith({id: 'template-1', source, workspaceId: '7'});
        }
    );

    it('should capture the project and one event per template workflow on successful import', async () => {
        renderProjectTemplate();

        await userEvent.click(screen.getByRole('button', {name: 'Import now'}));

        expect(hoisted.captureProjectCreatedFromTemplate).toHaveBeenCalledTimes(1);
        expect(hoisted.captureProjectWorkflowCreatedFromTemplate).toHaveBeenCalledTimes(2);
        expect(hoisted.navigate).toHaveBeenCalledWith('/automation/projects', {state: {newlyCreatedProjectId: 42}});
    });

    it('should confirm the created project by name after a successful import', async () => {
        renderProjectTemplate();

        await userEvent.click(screen.getByRole('button', {name: 'Import now'}));

        expect(hoisted.toast).toHaveBeenCalledWith('Project "Template Project" created with 2 workflows.');
    });

    it.each([
        {contents: [{count: 2, directory: 'agents'}], message: 'with 2 agents', workflowCount: 0},
        {contents: [{count: 1, directory: 'data-syncs'}], message: 'with 1 data sync', workflowCount: 0},
        {
            contents: [
                {count: 1, directory: 'agents'},
                {count: 3, directory: 'data-syncs'},
            ],
            message: 'with 1 workflow, 1 agent and 3 data syncs',
            workflowCount: 1,
        },
    ])('should confirm a project created $message', async ({contents, message, workflowCount}) => {
        hoisted.contents = contents;
        hoisted.workflowCount = workflowCount;

        renderProjectTemplate();

        await userEvent.click(screen.getByRole('button', {name: 'Import now'}));

        expect(hoisted.toast).toHaveBeenCalledWith(`Project "Template Project" created ${message}.`);
    });

    it('should not list any content of an empty template', async () => {
        hoisted.workflowCount = 0;

        renderProjectTemplate();

        await userEvent.click(screen.getByRole('button', {name: 'Import now'}));

        expect(hoisted.toast).toHaveBeenCalledWith('Project "Template Project" created.');
    });

    it('should name the workspace the project will be created in', () => {
        renderProjectTemplate();

        expect(screen.getByText('Marketing Ops')).toBeInTheDocument();
    });

    it('should fall back to the current workspace when its name is unknown', () => {
        hoisted.workspaces = undefined;

        renderProjectTemplate();

        expect(screen.getByText('Creates a new project in your current workspace.')).toBeInTheDocument();
    });

    it('should disable the import button while the import is running', () => {
        hoisted.isPending = true;

        renderProjectTemplate();

        expect(screen.getByRole('button', {name: 'Importing…'})).toBeDisabled();
    });

    it('should ask for an organization admin when another user opens a template with workflows', () => {
        hoisted.isTenantAdmin = false;

        renderProjectTemplate(TemplateSource.Shared);

        expect(screen.getByRole('button', {name: 'Import now'})).toBeDisabled();
        expect(screen.getByText('Importing this template currently needs an organization admin.')).toBeInTheDocument();
    });

    it.each([
        {isLoading: true, isTenantAdmin: true},
        {isLoading: false, isTenantAdmin: true},
        {isLoading: true, isTenantAdmin: false},
    ])(
        'should announce that the template is loading and offer no import: $isLoading, $isTenantAdmin',
        ({isLoading, isTenantAdmin}) => {
            hoisted.isTenantAdmin = isTenantAdmin;
            hoisted.queryResult = {data: undefined, isLoading, isPending: true};

            renderProjectTemplate(TemplateSource.Shared);

            expect(screen.getByRole('status')).toHaveTextContent('Loading template');
            expect(screen.queryByText('Template not found')).not.toBeInTheDocument();
            expect(screen.queryByRole('button')).not.toBeInTheDocument();
        }
    );

    it.each([{isTenantAdmin: true}, {isTenantAdmin: false}])(
        'should offer a retry and no import when the template fails to load: $isTenantAdmin',
        async ({isTenantAdmin}) => {
            const refetch = vi.fn();

            hoisted.isTenantAdmin = isTenantAdmin;
            hoisted.queryResult = {
                data: undefined,
                error: new GraphQLResponseError('Shared project not found'),
                isError: true,
                refetch,
            };

            renderProjectTemplate(TemplateSource.Shared);

            expect(screen.getByText("Couldn't load this template")).toBeInTheDocument();
            expect(screen.getByText('Shared project not found')).toBeInTheDocument();
            expect(screen.queryByRole('button', {name: 'Import now'})).not.toBeInTheDocument();

            await userEvent.click(screen.getByRole('button', {name: 'Try again'}));

            expect(refetch).toHaveBeenCalledTimes(1);
        }
    );

    it('should say the template was not found when the server returns none', () => {
        hoisted.queryResult = {data: {projectTemplate: null}};

        renderProjectTemplate(TemplateSource.Shared);

        expect(screen.getByText('Template not found')).toBeInTheDocument();
        expect(screen.queryByRole('button')).not.toBeInTheDocument();
        expect(screen.getByRole('link', {name: 'Back to Projects'})).toHaveAttribute('href', '/automation/projects');
    });

    it('should preview the first workflow of the template by default', () => {
        renderProjectTemplate();

        expect(screen.getByTestId('workflow-preview')).toHaveTextContent('First Workflow: Log it');
        expect(screen.getByRole('button', {name: /First Workflow/})).toHaveAttribute('aria-pressed', 'true');
    });

    it('should preview the workflow the user selects', async () => {
        renderProjectTemplate();

        await userEvent.click(screen.getByRole('button', {name: /Second Workflow/}));

        expect(screen.getByTestId('workflow-preview')).toHaveTextContent('Second Workflow:');
        expect(screen.getByRole('button', {name: /Second Workflow/})).toHaveAttribute('aria-pressed', 'true');
        expect(screen.getByRole('button', {name: /First Workflow/})).toHaveAttribute('aria-pressed', 'false');
    });
});
