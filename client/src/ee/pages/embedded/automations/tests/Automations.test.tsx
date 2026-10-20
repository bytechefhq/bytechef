import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {act, createTestQueryClientWrapper, screen, userEvent, waitFor, within} from '@/shared/util/test-utils';
import {render} from '@testing-library/react';
import {ReactElement, ReactNode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import Automations from '../Automations';
import useAutomationExecutionsSheetStore from '../stores/useAutomationExecutionsSheetStore';

const scopeHoisted = vi.hoisted(() => ({
    grants: undefined as Record<number, string[]> | undefined,
    useRealScopeHook: false,
}));

vi.mock('@/shared/hooks/useHasEmbeddedScope', async (importOriginal) => {
    const actual = await importOriginal<typeof import('@/shared/hooks/useHasEmbeddedScope')>();

    return {
        ...actual,
        useHasEmbeddedScope: (scope: string, environmentId?: number) =>
            scopeHoisted.useRealScopeHook
                ? actual.useHasEmbeddedScope(scope as never, environmentId)
                : scopeHoisted.grants === undefined || (scopeHoisted.grants[environmentId ?? 0] ?? []).includes(scope),
    };
});

const renderWithProviders = (ui: ReactElement) => {
    const QueryClientWrapper = createTestQueryClientWrapper();

    const wrapper = ({children}: {children: ReactNode}) => (
        <QueryClientWrapper>
            <TooltipProvider>{children}</TooltipProvider>
        </QueryClientWrapper>
    );

    return render(ui, {wrapper});
};

const hoisted = vi.hoisted(() => {
    return {
        categories: [] as Array<{id: string; name: string}>,
        categoriesIsLoading: false,
        configurations: [] as Array<{
            automationHubVisible: boolean;
            enabled: boolean;
            environmentId: string;
            id: string;
            lastModifiedDate: string | null;
            projectId: string;
            projectVersion: number;
            workflows: Array<{
                awaitedInputLabels: string[];
                enabled: boolean;
                label: string | null;
                workflowUuid: string;
            }>;
        }>,
        createCodeWorkflowMutate: vi.fn(),
        createProjectMutate: vi.fn(),
        createWorkflowMutate: vi.fn(),
        deleteProjectMutate: vi.fn(),
        deleteWorkflowMutate: vi.fn(),
        navigateMock: vi.fn(),
        projects: [] as Array<{
            codeWorkflowLanguage?: string;
            codeWorkflowProject?: boolean;
            categoryId: string | null;
            description: string | null;
            id: string;
            lastPublishedVersion: number | null;
            name: string;
            published: boolean;
            tagIds: Array<string>;
            workflowTemplates: Array<{
                components?: Array<unknown>;
                description: string | null;
                label: string | null;
                triggers?: Array<unknown>;
                workflowUuid: string;
            }>;
        }>,
        publishProjectMutate: vi.fn(),
        publishProjectMutationOptions: undefined as {onSuccess?: () => void} | undefined,
        searchParams: new URLSearchParams(),
        tags: [] as Array<{id: string; name: string}>,
        toast: vi.fn(),
        updateProjectMutate: vi.fn(),
        updateWorkflowMultipleCopiesAllowedMutate: vi.fn(),
        updateWorkflowMutate: vi.fn(),
        updateWorkflowPermissionExpressionMutate: vi.fn(),
        updateWorkflowReferencesAllowedMutate: vi.fn(),
    };
});

vi.mock('@/shared/queries/platform/environments.queries', () => ({
    useGetEnvironmentsQuery: () => ({data: [{id: 2, name: 'Staging'}]}),
}));

vi.mock('@/shared/middleware/graphql', () => ({
    CodeWorkflowLanguage: {Java: 'JAVA', Javascript: 'JAVASCRIPT', Python: 'PYTHON'},
    useAutomationProjectCategoriesQuery: () => ({
        data: {automationProjectCategories: hoisted.categories},
        error: null,
        isLoading: hoisted.categoriesIsLoading,
    }),
    useAutomationProjectConfigurationDeleteImpactQuery: () => ({data: undefined}),
    useAutomationProjectConfigurationsQuery: () => ({
        data: {automationProjectConfigurations: hoisted.configurations},
    }),
    useAutomationProjectTagsQuery: () => ({
        data: {automationProjectTags: hoisted.tags},
        error: null,
        isLoading: false,
    }),
    useAutomationProjectsQuery: () => ({
        data: {automationProjects: hoisted.projects},
        error: null,
        isLoading: false,
    }),
    useCreateAutomationProjectCodeWorkflowMutation: () => ({
        isPending: false,
        mutate: hoisted.createCodeWorkflowMutate,
    }),
    useCreateAutomationProjectMutation: () => ({
        isPending: false,
        mutate: hoisted.createProjectMutate,
    }),
    useCreateAutomationProjectWorkflowMutation: () => ({
        isPending: false,
        mutate: hoisted.createWorkflowMutate,
    }),
    useDeleteAutomationProjectConfigurationMutation: () => ({isPending: false, mutate: vi.fn()}),
    useDeleteAutomationProjectMutation: () => ({
        isPending: false,
        mutate: hoisted.deleteProjectMutate,
    }),
    useDeleteAutomationProjectWorkflowMutation: () => ({
        isPending: false,
        mutate: hoisted.deleteWorkflowMutate,
    }),
    useDuplicateAutomationProjectMutation: () => ({isPending: false, mutate: vi.fn()}),
    useDuplicateAutomationProjectWorkflowMutation: () => ({isPending: false, mutate: vi.fn()}),
    useEnableAutomationProjectConfigurationMutation: () => ({isPending: false, mutate: vi.fn()}),
    useEnableAutomationProjectConfigurationWorkflowMutation: () => ({isPending: false, mutate: vi.fn()}),
    useEnvironmentsQuery: () => ({data: {environments: []}}),
    usePublishAutomationProjectMutation: (options?: {onSuccess?: () => void}) => {
        hoisted.publishProjectMutationOptions = options;

        return {isPending: false, mutate: hoisted.publishProjectMutate};
    },
    useUpdateAutomationProjectMutation: () => ({
        isPending: false,
        mutate: hoisted.updateProjectMutate,
    }),
    useUpdateAutomationProjectWorkflowMultipleCopiesAllowedMutation: () => ({
        isPending: false,
        mutate: hoisted.updateWorkflowMultipleCopiesAllowedMutate,
    }),
    useUpdateAutomationProjectWorkflowMutation: () => ({
        isPending: false,
        mutate: hoisted.updateWorkflowMutate,
    }),
    useUpdateAutomationProjectWorkflowPermissionExpressionMutation: () => ({
        isPending: false,
        mutate: hoisted.updateWorkflowPermissionExpressionMutate,
    }),
    useUpdateAutomationProjectWorkflowReferencesAllowedMutation: () => ({
        isPending: false,
        mutate: hoisted.updateWorkflowReferencesAllowedMutate,
    }),
}));

vi.mock(
    '@/ee/pages/embedded/automations/components/automation-executions-sheet/AutomationExecutionsSheet',
    async () => {
        const {default: useAutomationExecutionsSheetStore} =
            await import('@/ee/pages/embedded/automations/stores/useAutomationExecutionsSheetStore');

        const AutomationExecutionsSheetMock = () => {
            const {automationExecutionsSheetOpen, projectName, workflow} = useAutomationExecutionsSheetStore();

            return automationExecutionsSheetOpen ? (
                <div>{`Executions sheet ${projectName} ${workflow?.workflowUuid}`}</div>
            ) : null;
        };

        return {default: AutomationExecutionsSheetMock};
    }
);

vi.mock('sonner', () => ({toast: hoisted.toast}));

vi.mock('react-router-dom', () => ({
    Link: ({children}: {children: React.ReactNode}) => <a>{children}</a>,
    useNavigate: () => hoisted.navigateMock,
    useSearchParams: () => [hoisted.searchParams, vi.fn()],
}));

vi.mock(import('@tanstack/react-query'), async (importOriginal) => {
    const actual = await importOriginal();

    return {
        ...actual,
        useQueryClient: () => ({invalidateQueries: vi.fn()}) as unknown as ReturnType<typeof actual.useQueryClient>,
    };
});

beforeEach(() => {
    scopeHoisted.grants = undefined;
    scopeHoisted.useRealScopeHook = false;

    authenticationStore.setState({account: undefined, authenticated: false});

    hoisted.categories = [];
    hoisted.categoriesIsLoading = false;
    hoisted.configurations = [];
    hoisted.createCodeWorkflowMutate.mockReset();
    hoisted.createProjectMutate.mockReset();
    hoisted.createWorkflowMutate.mockReset();
    hoisted.deleteProjectMutate.mockReset();
    hoisted.deleteWorkflowMutate.mockReset();
    hoisted.navigateMock.mockReset();
    hoisted.projects = [];
    hoisted.publishProjectMutate.mockReset();
    hoisted.publishProjectMutationOptions = undefined;
    hoisted.searchParams = new URLSearchParams();
    hoisted.tags = [];
    hoisted.toast.mockReset();
    hoisted.updateProjectMutate.mockReset();
    hoisted.updateWorkflowMutate.mockReset();
    hoisted.updateWorkflowMultipleCopiesAllowedMutate.mockReset();
    hoisted.updateWorkflowPermissionExpressionMutate.mockReset();
    hoisted.updateWorkflowReferencesAllowedMutate.mockReset();

    useAutomationExecutionsSheetStore.setState({
        automationExecutionsSheetOpen: false,
        environmentId: undefined,
        projectName: undefined,
        workflow: undefined,
    });
});

describe('Automations', () => {
    it('renders the empty state when there are no projects', () => {
        hoisted.projects = [];

        renderWithProviders(<Automations />);

        expect(screen.getByText('Create your first project')).toBeInTheDocument();
        expect(screen.getByRole('link', {name: /How automations work/})).toHaveAttribute(
            'href',
            'https://docs.bytechef.io/platform/embedded/build/automations'
        );
        expect(screen.getByRole('button', {name: /create project/i})).toBeInTheDocument();

        const steps = screen.getByRole('list', {name: 'Getting started'});

        expect(
            within(steps)
                .getAllByRole('listitem')
                .map((step) => step.textContent)
        ).toEqual([
            expect.stringContaining('Create a project'),
            expect.stringContaining('Add workflow templates'),
            expect.stringContaining('Release a configuration'),
        ]);
    });

    it('renders the project list from the query', () => {
        hoisted.projects = [
            {
                categoryId: null,
                description: 'CRM project',
                id: 'project-1',
                lastPublishedVersion: null,
                name: 'CRM Project',
                published: false,
                tagIds: [],
                workflowTemplates: [{description: null, label: 'Sync Contacts', workflowUuid: 'wf-1'}],
            },
        ];

        renderWithProviders(<Automations />);

        expect(screen.getByText('CRM Project')).toBeInTheDocument();
        expect(screen.getByText('DRAFT')).toBeInTheDocument();
    });

    it('keeps the header and reports no match when a filter excludes every project', () => {
        hoisted.projects = [
            {
                categoryId: null,
                description: null,
                id: 'project-1',
                lastPublishedVersion: null,
                name: 'CRM Project',
                published: false,
                tagIds: [],
                workflowTemplates: [],
            },
        ];
        hoisted.searchParams = new URLSearchParams('tagId=2');

        renderWithProviders(<Automations />);

        expect(screen.getByRole('heading', {name: 'No matching projects'})).toBeInTheDocument();
        expect(screen.getByText('Try a different filter.')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'New Project'})).toBeInTheDocument();
        expect(screen.queryByText('CRM Project')).not.toBeInTheDocument();
    });

    it('renders the Categories and Tags filter sidebar sections', () => {
        hoisted.categories = [{id: '1', name: 'CRM'}];
        hoisted.tags = [{id: '2', name: 'lead'}];
        hoisted.projects = [
            {
                categoryId: '1',
                description: null,
                id: 'project-1',
                lastPublishedVersion: null,
                name: 'CRM Project',
                published: false,
                tagIds: ['2'],
                workflowTemplates: [],
            },
        ];

        renderWithProviders(<Automations />);

        expect(screen.getByText('Categories')).toBeInTheDocument();
        expect(screen.getByText('Tags')).toBeInTheDocument();
        expect(screen.getByText('CRM')).toBeInTheDocument();
        expect(screen.getAllByText('lead').length).toBeGreaterThan(0);
    });

    it('shows only categories returned by the embedded categories query in the filter sidebar', () => {
        hoisted.categories = [{id: '1', name: 'Used'}];
        hoisted.projects = [
            {
                categoryId: '1',
                description: null,
                id: 'project-1',
                lastPublishedVersion: null,
                name: 'Used Project',
                published: false,
                tagIds: [],
                workflowTemplates: [],
            },
        ];

        renderWithProviders(<Automations />);

        expect(screen.getByText('Used')).toBeInTheDocument();
        expect(screen.queryByText('Unused')).toBeNull();
    });

    it('hides the left sidebar and shows the page title in the main header on first run', () => {
        hoisted.projects = [];

        renderWithProviders(<Automations />);

        expect(screen.getByText('Create your first project')).toBeInTheDocument();
        expect(screen.getAllByText('Automations')).toHaveLength(1);
        expect(screen.queryByRole('button', {name: /^new project$/i})).toBeNull();
        expect(screen.queryByText('Categories')).toBeNull();
    });

    it('keeps the left sidebar hidden until the categories and tags have loaded', () => {
        hoisted.categoriesIsLoading = true;
        hoisted.projects = [
            {
                categoryId: null,
                description: null,
                id: 'project-1',
                lastPublishedVersion: null,
                name: 'Loaded Project',
                published: false,
                tagIds: [],
                workflowTemplates: [],
            },
        ];

        renderWithProviders(<Automations />);

        expect(screen.getByText('Loaded Project')).toBeInTheDocument();
        expect(screen.queryByText('Categories')).toBeNull();
    });

    it('opens the project dialog when New Project is clicked', async () => {
        const user = userEvent.setup();

        renderWithProviders(<Automations />);

        await user.click(screen.getByRole('button', {name: /create project/i}));

        expect(await screen.findByPlaceholderText('My CRM Project')).toBeInTheDocument();
        expect(screen.getByText('Use this to create a project which will contain workflows')).toBeInTheDocument();
    });

    it('lists New Project, New Code Project and Import Code Project in the create menu', async () => {
        const user = userEvent.setup();

        hoisted.projects = [];

        renderWithProviders(<Automations />);

        await user.click(screen.getByRole('button', {name: /more project options/i}));

        const menuItems = await screen.findAllByRole('menuitem');

        expect(menuItems.map((menuItem) => menuItem.textContent)).toEqual([
            'New Project',
            'New Code ProjectBeta',
            'Import Code ProjectBeta',
        ]);
    });

    it('creates a code project from the New Code Project menu item and opens its editor', async () => {
        const user = userEvent.setup();

        hoisted.projects = [];
        hoisted.createCodeWorkflowMutate.mockImplementation((_variables, options) =>
            options?.onSuccess?.({createAutomationProjectCodeWorkflow: '7'})
        );

        renderWithProviders(<Automations />);

        await user.click(screen.getByRole('button', {name: /more project options/i}));
        await user.click(await screen.findByRole('menuitem', {name: 'New Code Project Beta'}));
        await user.type(await screen.findByPlaceholderText('My CRM Project'), 'orders');
        await user.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => expect(hoisted.navigateMock).toHaveBeenCalledWith('/embedded/automations/projects/7/code'));
    });

    it('opens the project dialog from the New Project menu item', async () => {
        const user = userEvent.setup();

        hoisted.projects = [];

        renderWithProviders(<Automations />);

        await user.click(screen.getByRole('button', {name: /more project options/i}));
        await user.click(await screen.findByRole('menuitem', {name: 'New Project'}));

        expect(await screen.findByPlaceholderText('My CRM Project')).toBeInTheDocument();
    });

    it('opens the import dialog from the Import Code Project menu item', async () => {
        const user = userEvent.setup();

        hoisted.projects = [];

        renderWithProviders(<Automations />);

        await user.click(screen.getByRole('button', {name: /more project options/i}));
        await user.click(await screen.findByRole('menuitem', {name: 'Import Code Project Beta'}));

        expect(await screen.findByRole('dialog', {name: 'Import Code Project'})).toBeInTheDocument();
    });

    it('calls the create project mutation when the dialog is submitted', async () => {
        const user = userEvent.setup();

        renderWithProviders(<Automations />);

        await user.click(screen.getByRole('button', {name: /create project/i}));

        const nameInput = await screen.findByPlaceholderText('My CRM Project');

        await user.type(nameInput, 'New Project');

        await user.click(screen.getByRole('button', {name: /^save$/i}));

        expect(hoisted.createProjectMutate).toHaveBeenCalledTimes(1);
        expect(hoisted.createProjectMutate.mock.calls[0][0]).toMatchObject({name: 'New Project'});
    });

    it('calls the update mutation with tag names when a tag is removed from the inline tag list', async () => {
        const user = userEvent.setup();

        hoisted.tags = [{id: '1', name: 'sales'}];
        hoisted.projects = [
            {
                categoryId: null,
                description: null,
                id: 'project-tag-1',
                lastPublishedVersion: null,
                name: 'Tagged Project',
                published: false,
                tagIds: ['1'],
                workflowTemplates: [],
            },
        ];

        renderWithProviders(<Automations />);

        await user.click(screen.getByRole('button', {name: 'Remove tag'}));

        expect(hoisted.updateProjectMutate).toHaveBeenCalledTimes(1);

        const mutateArg = hoisted.updateProjectMutate.mock.calls[0][0];

        expect(mutateArg).toMatchObject({
            category: undefined,
            description: undefined,
            id: 'project-tag-1',
            name: 'Tagged Project',
            tags: [],
        });
    });

    it('publishes with a description from the dialog opened by Publish in the project menu', async () => {
        const user = userEvent.setup();

        hoisted.projects = [
            {
                categoryId: null,
                description: null,
                id: 'project-9',
                lastPublishedVersion: null,
                name: 'Publishable Project',
                published: false,
                tagIds: [],
                workflowTemplates: [
                    {components: [], description: null, label: 'Sync Contacts', triggers: [], workflowUuid: 'wf-9'},
                ],
            },
        ];

        renderWithProviders(<Automations />);

        await user.click(screen.getByTestId('project-9-moreProjectActionsButton'));

        await user.click(await screen.findByRole('menuitem', {name: /publish/i}));

        expect(hoisted.publishProjectMutate).not.toHaveBeenCalled();

        const publishDialog = await screen.findByRole('dialog', {name: 'Publish Project Publishable Project'});

        await user.type(within(publishDialog).getByLabelText('Description'), 'First release');

        await user.click(within(publishDialog).getByRole('button', {name: 'Publish'}));

        expect(hoisted.publishProjectMutate).toHaveBeenCalledWith({description: 'First release', id: 'project-9'});

        act(() => {
            hoisted.publishProjectMutationOptions?.onSuccess?.();
        });

        await waitFor(() =>
            expect(screen.queryByRole('dialog', {name: 'Publish Project Publishable Project'})).not.toBeInTheDocument()
        );

        expect(hoisted.toast).toHaveBeenCalledWith('The project has been published.');
    });

    it('opens the Create Workflow dialog when New Workflow is picked from the project menu', async () => {
        const user = userEvent.setup();

        hoisted.projects = [
            {
                categoryId: null,
                description: null,
                id: 'project-10',
                lastPublishedVersion: null,
                name: 'My Project',
                published: false,
                tagIds: [],
                workflowTemplates: [],
            },
        ];

        renderWithProviders(<Automations />);

        await user.click(screen.getByRole('button', {name: 'More Project Actions'}));

        await user.click(await screen.findByRole('menuitem', {name: 'New Workflow'}));

        expect(await screen.findByRole('heading', {name: 'Create Workflow'})).toBeInTheDocument();
        expect(screen.getByText('Create a new workflow by filling out the form below.')).toBeInTheDocument();
    });

    it('calls the create workflow mutation with label and definition on dialog save', async () => {
        const user = userEvent.setup();

        hoisted.projects = [
            {
                categoryId: null,
                description: null,
                id: 'project-11',
                lastPublishedVersion: null,
                name: 'My Project',
                published: false,
                tagIds: [],
                workflowTemplates: [],
            },
        ];

        renderWithProviders(<Automations />);

        await user.click(screen.getByRole('button', {name: 'More Project Actions'}));

        await user.click(await screen.findByRole('menuitem', {name: 'New Workflow'}));

        const labelInput = await screen.findByRole('textbox', {name: /label/i});

        await user.type(labelInput, 'My New Workflow');

        await user.click(screen.getByRole('button', {name: /^save$/i}));

        expect(hoisted.createWorkflowMutate).toHaveBeenCalledTimes(1);

        const {definition, projectId} = hoisted.createWorkflowMutate.mock.calls[0][0];

        expect(projectId).toBe('project-11');

        const parsed = JSON.parse(definition);

        expect(parsed.label).toBe('My New Workflow');
    });

    it("opens a workflow's executions from its configuration without opening the editor", async () => {
        const user = userEvent.setup();

        hoisted.configurations = [
            {
                automationHubVisible: true,
                enabled: true,
                environmentId: '2',
                id: 'configuration-13',
                lastModifiedDate: null,
                projectId: 'project-13',
                projectVersion: 1,
                workflows: [{awaitedInputLabels: [], enabled: true, label: 'Mailer', workflowUuid: 'wf-uuid-13'}],
            },
        ];

        hoisted.projects = [
            {
                categoryId: null,
                description: null,
                id: 'project-13',
                lastPublishedVersion: 1,
                name: 'Mail Project',
                published: true,
                tagIds: [],
                workflowTemplates: [
                    {
                        components: [],
                        description: null,
                        label: 'Mailer',
                        lastModifiedDate: null,
                        permissionExpression: null,
                        triggers: [],
                        workflowId: 'draft-wf-13',
                        workflowUuid: 'wf-uuid-13',
                    } as unknown as {description: string | null; label: string | null; workflowUuid: string},
                ],
            },
        ];

        renderWithProviders(<Automations />);

        await user.click(screen.getByText('1 workflow'));
        await user.click(screen.getByRole('tab', {name: 'Configurations'}));

        await user.click(await screen.findByRole('button', {name: 'Mailer'}));

        expect(await screen.findByText('Executions sheet Mail Project wf-uuid-13')).toBeInTheDocument();
        expect(hoisted.navigateMock).not.toHaveBeenCalled();
    });

    it('updates the workflow and then its permission expression when the edit dialog is saved', async () => {
        const user = userEvent.setup();

        hoisted.projects = [
            {
                categoryId: null,
                description: null,
                id: 'project-12',
                lastPublishedVersion: null,
                name: 'My Project',
                published: false,
                tagIds: [],
                workflowTemplates: [
                    {
                        components: [],
                        description: 'Keeps contacts in sync',
                        label: 'Sync Contacts',
                        lastModifiedDate: null,
                        permissionExpression: null,
                        triggers: [],
                        workflowUuid: 'wf-uuid-12',
                    } as unknown as {description: string | null; label: string | null; workflowUuid: string},
                ],
            },
        ];

        hoisted.updateWorkflowMutate.mockImplementation((_variables, options) => options?.onSuccess?.());
        hoisted.updateWorkflowPermissionExpressionMutate.mockImplementation((_variables, options) =>
            options?.onSuccess?.()
        );

        renderWithProviders(<Automations />);

        await user.click(screen.getByText('1 workflow'));

        const workflowRowButtons = within((await screen.findByText('Sync Contacts')).closest('li')!).getAllByRole(
            'button'
        );

        await user.click(workflowRowButtons[workflowRowButtons.length - 1]);
        await user.click(await screen.findByRole('menuitem', {name: 'Edit'}));

        const labelInput = await screen.findByRole('textbox', {name: /label/i});

        await user.clear(labelInput);
        await user.type(labelInput, 'Sync All Contacts');

        await user.click(screen.getByRole('button', {name: /^save$/i}));

        expect(hoisted.createWorkflowMutate).not.toHaveBeenCalled();
        expect(hoisted.updateWorkflowMutate).toHaveBeenCalledWith(
            expect.objectContaining({label: 'Sync All Contacts', workflowUuid: 'wf-uuid-12'}),
            expect.anything()
        );
        expect(hoisted.updateWorkflowPermissionExpressionMutate).toHaveBeenCalledWith(
            expect.objectContaining({workflowUuid: 'wf-uuid-12'}),
            expect.anything()
        );
        expect(screen.queryByRole('textbox', {name: /label/i})).not.toBeInTheDocument();
    });

    it('saves the multiple copies switch after the permission expression', async () => {
        const user = userEvent.setup();

        hoisted.projects = [
            {
                categoryId: null,
                description: null,
                id: 'project-14',
                lastPublishedVersion: null,
                name: 'Agents',
                published: false,
                tagIds: [],
                workflowTemplates: [
                    {
                        components: [],
                        description: null,
                        label: 'Agent template',
                        lastModifiedDate: null,
                        multipleCopiesAllowed: false,
                        permissionExpression: null,
                        triggers: [],
                        workflowUuid: 'wf-uuid-14',
                    } as unknown as {description: string | null; label: string | null; workflowUuid: string},
                ],
            },
        ];

        hoisted.updateWorkflowMutate.mockImplementation((_variables, options) => options?.onSuccess?.());
        hoisted.updateWorkflowPermissionExpressionMutate.mockImplementation((_variables, options) =>
            options?.onSuccess?.()
        );
        hoisted.updateWorkflowMultipleCopiesAllowedMutate.mockImplementation((_variables, options) =>
            options?.onSuccess?.()
        );

        renderWithProviders(<Automations />);

        await user.click(screen.getByText('1 workflow'));

        const workflowRowButtons = within((await screen.findByText('Agent template')).closest('li')!).getAllByRole(
            'button'
        );

        await user.click(workflowRowButtons[workflowRowButtons.length - 1]);
        await user.click(await screen.findByRole('menuitem', {name: 'Edit'}));
        await user.click(await screen.findByRole('switch', {name: 'Users can make more than one copy'}));
        await user.click(screen.getByRole('button', {name: /^save$/i}));

        expect(hoisted.updateWorkflowMultipleCopiesAllowedMutate).toHaveBeenCalledWith(
            {multipleCopiesAllowed: true, workflowUuid: 'wf-uuid-14'},
            expect.anything()
        );
        expect(screen.queryByRole('textbox', {name: /label/i})).not.toBeInTheDocument();
    });

    it('leaves the multiple copies setting alone when the switch is unchanged', async () => {
        const user = userEvent.setup();

        hoisted.projects = [
            {
                categoryId: null,
                description: null,
                id: 'project-15',
                lastPublishedVersion: null,
                name: 'Reports',
                published: false,
                tagIds: [],
                workflowTemplates: [
                    {
                        components: [],
                        description: null,
                        label: 'Weekly report',
                        lastModifiedDate: null,
                        multipleCopiesAllowed: false,
                        permissionExpression: null,
                        triggers: [],
                        workflowUuid: 'wf-uuid-15',
                    } as unknown as {description: string | null; label: string | null; workflowUuid: string},
                ],
            },
        ];

        hoisted.updateWorkflowMutate.mockImplementation((_variables, options) => options?.onSuccess?.());
        hoisted.updateWorkflowPermissionExpressionMutate.mockImplementation((_variables, options) =>
            options?.onSuccess?.()
        );

        renderWithProviders(<Automations />);

        await user.click(screen.getByText('1 workflow'));

        const workflowRowButtons = within((await screen.findByText('Weekly report')).closest('li')!).getAllByRole(
            'button'
        );

        await user.click(workflowRowButtons[workflowRowButtons.length - 1]);
        await user.click(await screen.findByRole('menuitem', {name: 'Edit'}));
        await user.click(screen.getByRole('button', {name: /^save$/i}));

        expect(hoisted.updateWorkflowMultipleCopiesAllowedMutate).not.toHaveBeenCalled();
        expect(hoisted.updateWorkflowReferencesAllowedMutate).not.toHaveBeenCalled();
        expect(screen.queryByRole('textbox', {name: /label/i})).not.toBeInTheDocument();
    });

    it('saves the references switch turned off', async () => {
        const user = userEvent.setup();

        hoisted.projects = [
            {
                categoryId: null,
                description: null,
                id: 'project-16',
                lastPublishedVersion: null,
                name: 'Agents',
                published: false,
                tagIds: [],
                workflowTemplates: [
                    {
                        components: [],
                        description: null,
                        label: 'Copy only template',
                        lastModifiedDate: null,
                        multipleCopiesAllowed: false,
                        permissionExpression: null,
                        referencesAllowed: true,
                        triggers: [],
                        workflowUuid: 'wf-uuid-16',
                    } as unknown as {description: string | null; label: string | null; workflowUuid: string},
                ],
            },
        ];

        hoisted.updateWorkflowMutate.mockImplementation((_variables, options) => options?.onSuccess?.());
        hoisted.updateWorkflowPermissionExpressionMutate.mockImplementation((_variables, options) =>
            options?.onSuccess?.()
        );
        hoisted.updateWorkflowReferencesAllowedMutate.mockImplementation((_variables, options) =>
            options?.onSuccess?.()
        );

        renderWithProviders(<Automations />);

        await user.click(screen.getByText('1 workflow'));

        const workflowRowButtons = within((await screen.findByText('Copy only template')).closest('li')!).getAllByRole(
            'button'
        );

        await user.click(workflowRowButtons[workflowRowButtons.length - 1]);
        await user.click(await screen.findByRole('menuitem', {name: 'Edit'}));
        await user.click(await screen.findByRole('switch', {name: 'Users can add it as a reference'}));
        await user.click(screen.getByRole('button', {name: /^save$/i}));

        expect(hoisted.updateWorkflowReferencesAllowedMutate).toHaveBeenCalledWith(
            {referencesAllowed: false, workflowUuid: 'wf-uuid-16'},
            expect.anything()
        );
        expect(hoisted.updateWorkflowMultipleCopiesAllowedMutate).not.toHaveBeenCalled();
        expect(screen.queryByRole('textbox', {name: /label/i})).not.toBeInTheDocument();
    });

    it('opens the code editor for a workflow of a code project and the visual editor otherwise', async () => {
        const user = userEvent.setup();

        hoisted.projects = [
            {
                categoryId: null,
                codeWorkflowLanguage: 'JAVASCRIPT',
                codeWorkflowProject: true,
                description: null,
                id: 'code-project-1',
                lastPublishedVersion: null,
                name: 'Code Project',
                published: false,
                tagIds: [],
                workflowTemplates: [
                    {components: [], description: null, label: 'Code Flow', triggers: [], workflowUuid: 'code-wf-1'},
                ],
            },
            {
                categoryId: null,
                codeWorkflowProject: false,
                description: null,
                id: 'visual-project-1',
                lastPublishedVersion: null,
                name: 'Visual Project',
                published: false,
                tagIds: [],
                workflowTemplates: [
                    {
                        components: [],
                        description: null,
                        label: 'Visual Flow',
                        triggers: [],
                        workflowUuid: 'visual-wf-1',
                    },
                ],
            },
        ];

        renderWithProviders(<Automations />);

        const [codeProjectWorkflowCount, visualProjectWorkflowCount] = screen.getAllByText('1 workflow');

        await user.click(codeProjectWorkflowCount);
        await user.click(await screen.findByText('Code Flow'));

        expect(hoisted.navigateMock).toHaveBeenLastCalledWith('/embedded/automations/projects/code-project-1/code');

        await user.click(visualProjectWorkflowCount);
        await user.click(await screen.findByText('Visual Flow'));

        expect(hoisted.navigateMock).toHaveBeenLastCalledWith('/embedded/automations/visual-wf-1/editor');
    });

    it('opens the visual editor for a workflow of a Java code project', async () => {
        const user = userEvent.setup();

        hoisted.projects = [
            {
                categoryId: null,
                codeWorkflowLanguage: 'JAVA',
                codeWorkflowProject: true,
                description: null,
                id: 'java-project-1',
                lastPublishedVersion: null,
                name: 'Java Project',
                published: false,
                tagIds: [],
                workflowTemplates: [
                    {components: [], description: null, label: 'Java Flow', triggers: [], workflowUuid: 'java-wf-1'},
                ],
            },
        ];

        renderWithProviders(<Automations />);

        await user.click(screen.getByText('1 workflow'));
        await user.click(await screen.findByText('Java Flow'));

        expect(hoisted.navigateMock).toHaveBeenLastCalledWith('/embedded/automations/java-wf-1/editor');
    });
});

describe('Automations gating', () => {
    const project = {
        categoryId: null,
        description: null,
        id: 'project-1',
        lastPublishedVersion: null,
        name: 'Gated Project',
        published: false,
        tagIds: [],
        workflowTemplates: [{components: [], description: null, label: 'Flow', triggers: [], workflowUuid: 'flow-1'}],
    };

    const openProjectMenu = async () => {
        await userEvent.click(screen.getByTestId('project-1-moreProjectActionsButton'));
    };

    it('testAViewerSeesNoCreateEditPublishOrDeleteOnTheHubPage', async () => {
        hoisted.projects = [project];
        scopeHoisted.grants = {[-1]: ['WORKFLOW_EDIT', 'WORKFLOW_VIEW'], 0: ['WORKFLOW_VIEW']};

        renderWithProviders(<Automations />);

        await userEvent.click(screen.getByText('1 workflow'));

        expect(screen.queryByRole('button', {name: 'New Project'})).not.toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Create Workflow'})).not.toBeInTheDocument();

        await openProjectMenu();

        expect(screen.queryByRole('menuitem', {name: /publish/i})).not.toBeInTheDocument();
        expect(screen.queryByRole('menuitem', {name: 'New Workflow'})).not.toBeInTheDocument();
        expect(screen.queryByRole('menuitem', {name: 'Edit Project'})).not.toBeInTheDocument();
        expect(screen.queryByRole('menuitem', {name: 'Delete Project'})).not.toBeInTheDocument();
    });

    it('testAnEditorBuildsWorkflowsButCannotDeleteOrConfigureTheProject', async () => {
        hoisted.projects = [project];
        scopeHoisted.grants = {
            [-1]: ['INTEGRATION_PUBLISH', 'WORKFLOW_CREATE', 'WORKFLOW_EDIT', 'WORKFLOW_VIEW'],
            0: ['WORKFLOW_CREATE', 'WORKFLOW_EDIT', 'WORKFLOW_VIEW'],
        };

        renderWithProviders(<Automations />);

        await userEvent.click(screen.getByText('1 workflow'));

        expect(screen.getByRole('button', {name: 'Create Workflow'})).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'New Project'})).not.toBeInTheDocument();

        await openProjectMenu();

        expect(await screen.findByRole('menuitem', {name: /publish/i})).toBeInTheDocument();
        expect(screen.getByRole('menuitem', {name: 'New Workflow'})).toBeInTheDocument();
        expect(screen.queryByRole('menuitem', {name: 'Edit Project'})).not.toBeInTheDocument();
        expect(screen.queryByRole('menuitem', {name: 'Delete Project'})).not.toBeInTheDocument();
    });

    it('testATenantAdminSeesEveryHubControl', async () => {
        hoisted.projects = [project];
        scopeHoisted.useRealScopeHook = true;

        authenticationStore.setState({
            account: {authorities: ['ROLE_ADMIN'], login: 'admin'} as never,
            authenticated: true,
        });

        renderWithProviders(<Automations />);

        await userEvent.click(screen.getByText('1 workflow'));

        expect(screen.getByRole('button', {name: 'New Project'})).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Create Workflow'})).toBeInTheDocument();

        await openProjectMenu();

        expect(await screen.findByRole('menuitem', {name: /publish/i})).toBeInTheDocument();
        expect(screen.getByRole('menuitem', {name: 'Edit Project'})).toBeInTheDocument();
        expect(screen.getByRole('menuitem', {name: 'Delete Project'})).toBeInTheDocument();
    });
});
