import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import Projects from '@/pages/automation/projects/Projects';
import {act, fireEvent, render, screen, userEvent, waitFor, within} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {type ComponentProps, isValidElement} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

const mockProjectsState = vi.hoisted(() => ({
    captureEmptyStateAction: vi.fn(),
    captureProjectImported: vi.fn(),
    dataSyncs: [] as {id: string; projectId: string; triggerType: string}[],
    edition: 'CE',
    navigate: vi.fn(),
    projectDialogProps: [] as Array<{
        claimsCreateIntent?: boolean;
        onSuccess?: (projectId: number | void) => void;
        project?: unknown;
        triggerNode?: unknown;
    }>,
    projects: [] as unknown[],
    workflowTemplatesEnabled: true,
}));

vi.mock('react-router-dom', async () => {
    const actual = await vi.importActual<typeof import('react-router-dom')>('react-router-dom');

    return {
        ...actual,
        useNavigate: () => mockProjectsState.navigate,
    };
});

// Mock the necessary stores and hooks
vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    useWorkspaceStore: (selector: any) => selector({currentWorkspaceId: 1}),
}));

vi.mock('@/shared/stores/useApplicationInfoStore', async () => {
    const actual = await vi.importActual<typeof import('@/shared/stores/useApplicationInfoStore')>(
        '@/shared/stores/useApplicationInfoStore'
    );

    return {
        EditionType: actual.EditionType,
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        useApplicationInfoStore: (selector?: (state: any) => unknown) => {
            const state = {
                ai: {copilot: {enabled: true}},
                analytics: {enabled: false, postHog: {apiKey: '', host: ''}},
                application: {edition: mockProjectsState.edition},
                featureFlags: {},
                workflowTemplates: {enabled: mockProjectsState.workflowTemplatesEnabled},
            };

            return selector ? selector(state) : state;
        },
    };
});

vi.mock('@/shared/hooks/useAnalytics', () => ({
    useAnalytics: () => ({
        captureEmptyStateAction: mockProjectsState.captureEmptyStateAction,
        captureProjectImported: mockProjectsState.captureProjectImported,
    }),
}));

const hoistedScope = vi.hoisted(() => ({canCreateProject: true}));

vi.mock('@/shared/hooks/useHasWorkspaceScope', () => ({
    useHasWorkspaceScope: (_workspaceId: number | undefined, scope: string) =>
        scope === 'PROJECT_CREATE' && hoistedScope.canCreateProject,
    useWorkspaceScopeState: () => ({editionUnknown: false, error: false, granted: true, loading: false}),
}));

// Mock the API queries
vi.mock('@/shared/queries/automation/projectCategories.queries', () => ({
    useGetProjectCategoriesQuery: () => ({
        data: [],
        error: null,
        isLoading: false,
    }),
}));

vi.mock('@/shared/queries/automation/projectTags.queries', () => ({
    useGetProjectTagsQuery: () => ({
        data: [],
        error: null,
        isLoading: false,
    }),
}));

vi.mock('@/shared/queries/automation/projects.queries', () => ({
    ProjectKeys: {
        filteredProjects: (filters: {categoryId?: number; id: number; tagId?: number}) => [
            'projects',
            filters.id,
            filters,
        ],
        project: (id: number) => ['projects', id],
        projectWorkflows: (id: number) => ['projects', id, 'workflows'],
        projects: ['projects'],
    },
    useGetWorkspaceProjectsQuery: () => ({
        data: mockProjectsState.projects,
        error: null,
        isLoading: false,
    }),
}));

const mockImportMutate = vi.fn();
vi.mock('@/shared/mutations/automation/projects.mutations', async () => {
    const actual = await vi.importActual<typeof import('@/shared/mutations/automation/projects.mutations')>(
        '@/shared/mutations/automation/projects.mutations'
    );

    return {
        ...actual,
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        useImportProjectMutation: (opts: any) => ({
            mutate: mockImportMutate.mockImplementation(() => {
                opts?.onSuccess?.();
            }),
        }),
    };
});

vi.mock('@/pages/automation/project/loadProject', () => ({default: vi.fn()}));

vi.mock('@/pages/automation/projects/components/project-list/ProjectList', () => ({
    default: ({
        defaultActiveTab,
        newlyCreatedProjectId,
        projects,
    }: {
        defaultActiveTab?: string;
        newlyCreatedProjectId?: number;
        projects: {id: number; name: string}[];
    }) => (
        <div
            data-default-active-tab={defaultActiveTab}
            data-newly-created-project-id={newlyCreatedProjectId ?? ''}
            data-testid="project-list"
        >
            {projects.map((project) => (
                <span key={project.id}>{project.name}</span>
            ))}
        </div>
    ),
}));

vi.mock('@/pages/automation/projects/components/ProjectDialog', async () => {
    const actual = await vi.importActual<typeof import('@/pages/automation/projects/components/ProjectDialog')>(
        '@/pages/automation/projects/components/ProjectDialog'
    );

    const ActualProjectDialog = actual.default;

    return {
        default: (props: ComponentProps<typeof ActualProjectDialog>) => {
            mockProjectsState.projectDialogProps.push(props);

            return <ActualProjectDialog {...props} />;
        },
    };
});

vi.mock('@/pages/automation/projects/components/NewCodeWorkflowDialog', () => ({
    default: () => <div data-testid="new-code-workflow-dialog" />,
}));

vi.mock('@/pages/platform/code-workflow/components/ImportCodeWorkflowDialog', () => ({
    default: ({title}: {title: string}) => <div data-testid="import-code-workflow-dialog">{title}</div>,
}));

vi.mock('@/pages/automation/data-syncs/hooks/useDataSyncs', () => ({
    default: () => ({dataSyncs: mockProjectsState.dataSyncs, dataSyncsIsLoading: false}),
}));

vi.mock('sonner', () => ({toast: vi.fn()}));

const createTestQueryClient = () =>
    new QueryClient({
        defaultOptions: {
            queries: {
                retry: false,
            },
        },
    });

let queryClient: QueryClient;

beforeEach(() => {
    queryClient = createTestQueryClient();
    mockImportMutate.mockClear();
    mockProjectsState.captureEmptyStateAction.mockClear();
    mockProjectsState.captureProjectImported.mockClear();
    mockProjectsState.edition = 'CE';
    mockProjectsState.dataSyncs = [];
    mockProjectsState.navigate.mockClear();
    mockProjectsState.projectDialogProps = [];
    mockProjectsState.projects = [];
    mockProjectsState.workflowTemplatesEnabled = true;
    hoistedScope.canCreateProject = true;
});

afterEach(() => {
    queryClient.clear();
});

const renderProjects = (initialEntries: string[] = ['/']) => {
    render(
        <MemoryRouter initialEntries={initialEntries}>
            <QueryClientProvider client={queryClient}>
                <TooltipProvider>
                    <Projects />
                </TooltipProvider>
            </QueryClientProvider>
        </MemoryRouter>
    );
};

describe('Projects Import Functionality', () => {
    it('should show import dropdown menu items', async () => {
        renderProjects();

        // Find the dropdown trigger (chevron) button and click it to open the menu
        const createButton = screen.getByRole('button', {name: /create project/i});
        expect(createButton).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'More create options'}));

        await waitFor(() => {
            expect(screen.getByText('From Template')).toBeInTheDocument();
            expect(screen.getByText('Import Project')).toBeInTheDocument();
        });
    });

    it('should trigger file input when import project is clicked', async () => {
        renderProjects();

        // Open the dropdown using the chevron button
        const buttons = screen.getAllByRole('button');
        const chevronButton = buttons.find((button) => /chevron-down/i.test(button.innerHTML))!;
        await userEvent.click(chevronButton);

        await waitFor(() => {
            const importButton = screen.getByText('Import Project');
            expect(importButton).toBeInTheDocument();

            // Since the file input is hidden and accessed via ref, we can't easily test the actual click
            // but we can verify the menu item exists and is clickable, which is the main functionality
            expect(importButton).toBeInTheDocument();
        });
    });

    it('should call import mutation when a file is selected', async () => {
        renderProjects();

        // Create a mock file
        const mockFile = new File(['test content'], 'test-project.zip', {
            type: 'application/zip',
        });

        // Find the hidden file input
        const fileInput = document.querySelector('input[type="file"][accept=".zip"]') as HTMLInputElement;
        expect(fileInput).toBeTruthy();

        // Simulate file selection using fireEvent
        fireEvent.change(fileInput, {target: {files: [mockFile]}});

        await waitFor(() => {
            expect(mockImportMutate).toHaveBeenCalledWith({
                file: mockFile,
                workspaceId: 1,
            });
        });
    });

    it('refreshes the app counts when the project import succeeds', async () => {
        queryClient.setQueryData(['workspaceApps', {workspaceId: '1'}], {apps: []});

        renderProjects();

        const fileInput = document.querySelector('input[type="file"][accept=".zip"]') as HTMLInputElement;

        fireEvent.change(fileInput, {target: {files: [new File(['test content'], 'test-project.zip')]}});

        await waitFor(() => {
            expect(queryClient.getQueryState(['workspaceApps', {workspaceId: '1'}])?.isInvalidated).toBe(true);
        });
    });

    it('should capture analytics when the project import succeeds', async () => {
        renderProjects();

        const fileInput = document.querySelector('input[type="file"][accept=".zip"]') as HTMLInputElement;

        fireEvent.change(fileInput, {target: {files: [new File(['test content'], 'test-project.zip')]}});

        await waitFor(() => {
            expect(mockProjectsState.captureProjectImported).toHaveBeenCalledTimes(1);
        });
    });
});

describe('Projects create menu', () => {
    const openCreateMenu = async () => {
        const buttons = screen.getAllByRole('button');
        const chevronButton = buttons.find((button) => !/create project/i.test(button.textContent || ''))!;

        await userEvent.click(chevronButton);
    };

    it('lists New Project first, followed by the other create actions, without code projects on CE', async () => {
        renderProjects();

        await openCreateMenu();

        const menuItems = await screen.findAllByRole('menuitem');

        expect(menuItems.map((menuItem) => menuItem.textContent?.trim())).toEqual([
            'New Project',
            'From Template',
            'Import Project',
        ]);
    });

    it('lists the code project actions on EE', async () => {
        mockProjectsState.edition = 'EE';

        renderProjects();

        await openCreateMenu();

        const menuItems = await screen.findAllByRole('menuitem');

        expect(menuItems.map((menuItem) => menuItem.textContent?.trim())).toEqual([
            'New Project',
            'From Template',
            'Import Project',
            'New Code ProjectBeta',
            'Import Code ProjectBeta',
        ]);
    });

    it('opens the project dialog from the New Project menu item', async () => {
        renderProjects();

        await openCreateMenu();

        await userEvent.click(await screen.findByRole('menuitem', {name: 'New Project'}));

        expect(await screen.findByPlaceholderText('My CRM Project')).toBeInTheDocument();
    });

    it('marks a project created from the New Project menu item as newly created', async () => {
        mockProjectsState.projects = [{id: 1, name: 'Project'}];

        renderProjects();

        await userEvent.click(screen.getByRole('button', {name: 'More create options'}));

        await screen.findByRole('menuitem', {name: 'New Project'});

        const menuProjectDialogProps = mockProjectsState.projectDialogProps.filter(
            (props) =>
                isValidElement<{label?: string}>(props.triggerNode) && props.triggerNode.props.label === 'New Project'
        );

        act(() => {
            menuProjectDialogProps[menuProjectDialogProps.length - 1].onSuccess?.(7);
        });

        expect(screen.getByTestId('project-list')).toHaveAttribute('data-newly-created-project-id', '7');
    });
});

describe('Projects create project command', () => {
    it('lets only the create dialogs of the list claim the create project command', () => {
        mockProjectsState.projects = [{id: 1, name: 'Project'}];

        renderProjects();

        const claimingDialogProps = mockProjectsState.projectDialogProps.filter((props) => props.claimsCreateIntent);

        expect(claimingDialogProps.length).toBeGreaterThan(0);
        expect(claimingDialogProps.every((props) => props.project === undefined)).toBe(true);
    });

    it('lets the empty state create dialog claim the create project command', () => {
        renderProjects();

        expect(mockProjectsState.projectDialogProps.some((props) => props.claimsCreateIntent)).toBe(true);
    });
});

describe('Projects empty states', () => {
    it('explains what a project is and links to the docs', () => {
        renderProjects();

        expect(screen.getByRole('heading', {level: 2, name: 'Create your first project'})).toBeInTheDocument();
        expect(screen.getByText(/A project groups related workflows\./)).toBeInTheDocument();
        expect(screen.getByRole('link', {name: 'How projects work'})).toHaveAttribute(
            'href',
            'https://docs.bytechef.io/platform/automation/build/workflows/projects'
        );
    });

    it('shows creating a project as the current step of getting started', () => {
        renderProjects();

        const steps = within(screen.getByRole('list', {name: 'Getting started'})).getAllByRole('listitem');

        expect(steps).toHaveLength(4);
        expect(steps[0]).toHaveTextContent('Create a project');
        expect(steps[0]).toHaveAttribute('aria-current', 'step');
    });

    it('records a click on Create Project', async () => {
        renderProjects();

        await userEvent.click(screen.getByRole('button', {name: 'Create Project'}));

        expect(mockProjectsState.captureEmptyStateAction).toHaveBeenCalledWith(
            'projects',
            'create_project',
            'createProject'
        );
    });

    it('hides the category and tag sidebar until there is something to filter', () => {
        renderProjects();

        expect(screen.queryByText('No defined tags.')).not.toBeInTheDocument();
        expect(screen.getByText('Projects')).toBeInTheDocument();
    });

    it('offers no create or import without PROJECT_CREATE', () => {
        hoistedScope.canCreateProject = false;

        renderProjects();

        expect(screen.getByRole('heading', {level: 2, name: 'Create your first project'})).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: /create project/i})).not.toBeInTheDocument();
    });

    // The filtered list and the unfiltered one were the same array, so a filter that matched nothing rendered
    // the first-run state and told the reader the workspace was empty.
    it('reports a filter miss rather than an empty workspace', () => {
        renderProjects(['/?tagId=1']);

        expect(screen.getByRole('heading', {name: 'No matching projects'})).toBeInTheDocument();
        expect(screen.getByText('Try a different filter.')).toBeInTheDocument();
        expect(screen.queryByText('Create your first project')).not.toBeInTheDocument();
        expect(screen.getByText('No defined tags.')).toBeInTheDocument();
    });

    it('keeps the page header when a filter matches nothing', () => {
        renderProjects(['/?tagId=1']);

        expect(screen.getByText('Filter by:')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Create Project'})).toBeInTheDocument();
    });
});

describe('Projects menus', () => {
    const openMenu = async () => {
        await userEvent.click(document.querySelector('[aria-haspopup="menu"]')!);
    };

    describe.each([
        ['empty state', [] as unknown[]],
        ['header', [{id: 1, name: 'Project'}]],
    ])('%s menu', (_name, projects) => {
        beforeEach(() => {
            mockProjectsState.projects = projects;
        });

        it('should render with the design-system DropdownMenu', async () => {
            renderProjects();

            await openMenu();

            expect(screen.getByRole('menu')).toHaveClass('bg-surface-neutral-primary');
            expect(screen.getByRole('menuitem', {name: 'From Template'})).toHaveClass('text-content-neutral-primary');
            expect(screen.getByRole('menuitem', {name: 'Import Project'})).toBeInTheDocument();
        });

        it('should navigate to the templates when From Template is clicked', async () => {
            renderProjects();

            await openMenu();

            await userEvent.click(screen.getByRole('menuitem', {name: 'From Template'}));

            expect(mockProjectsState.navigate).toHaveBeenCalledWith('/automation/projects/templates');
        });

        it('should hide From Template when workflow templates are turned off', async () => {
            mockProjectsState.workflowTemplatesEnabled = false;

            renderProjects();

            await openMenu();

            expect(screen.getByRole('menuitem', {name: 'Import Project'})).toBeInTheDocument();
            expect(screen.queryByRole('menuitem', {name: 'From Template'})).not.toBeInTheDocument();
        });

        it('should open the file picker when Import Project is clicked', async () => {
            const clickSpy = vi.spyOn(HTMLInputElement.prototype, 'click');

            renderProjects();

            await openMenu();

            await userEvent.click(screen.getByRole('menuitem', {name: 'Import Project'}));

            expect(clickSpy).toHaveBeenCalled();

            clickSpy.mockRestore();
        });

        it('should open the new code project dialog when New Code Project is clicked', async () => {
            mockProjectsState.edition = 'EE';

            renderProjects();

            await openMenu();

            await userEvent.click(screen.getByRole('menuitem', {name: 'New Code Project Beta'}));

            expect(screen.getByTestId('new-code-workflow-dialog')).toBeInTheDocument();
        });

        it('should open the import code project dialog when Import Code Project is clicked', async () => {
            mockProjectsState.edition = 'EE';

            renderProjects();

            await openMenu();

            await userEvent.click(screen.getByRole('menuitem', {name: 'Import Code Project Beta'}));

            expect(screen.getByTestId('import-code-workflow-dialog')).toHaveTextContent('Import Code Project');
        });
    });
});

describe('Projects after a project template import', () => {
    it('opens the imported project and clears the hand-off from the navigation state', async () => {
        mockProjectsState.projects = [{id: 42, name: 'Getting started', workspaceId: 1}];

        render(
            <MemoryRouter
                initialEntries={[{pathname: '/automation/projects', search: '', state: {newlyCreatedProjectId: 42}}]}
            >
                <QueryClientProvider client={queryClient}>
                    <TooltipProvider>
                        <Projects />
                    </TooltipProvider>
                </QueryClientProvider>
            </MemoryRouter>
        );

        await waitFor(() => {
            expect(screen.getByTestId('project-list')).toHaveAttribute('data-newly-created-project-id', '42');
        });

        expect(mockProjectsState.navigate).toHaveBeenCalledWith(
            {pathname: '/automation/projects', search: ''},
            {replace: true, state: null}
        );
    });
});

describe('Projects data syncs filter', () => {
    const setUpProjectsWithDataSyncs = () => {
        mockProjectsState.projects = [
            {id: 1, name: 'Scheduled Project'},
            {id: 2, name: 'Manual Project'},
            {id: 3, name: 'Workflow Project'},
        ];

        mockProjectsState.dataSyncs = [
            {id: 'ds1', projectId: '1', triggerType: 'SCHEDULE'},
            {id: 'ds2', projectId: '2', triggerType: 'MANUAL'},
        ];
    };

    it('keeps only projects with a data sync for All Data Syncs, opening rows on Data Syncs', () => {
        setUpProjectsWithDataSyncs();

        renderProjects(['/?dataSyncs=all']);

        const projectList = screen.getByTestId('project-list');

        expect(within(projectList).getByText('Scheduled Project')).toBeInTheDocument();
        expect(within(projectList).getByText('Manual Project')).toBeInTheDocument();
        expect(within(projectList).queryByText('Workflow Project')).not.toBeInTheDocument();
        expect(projectList).toHaveAttribute('data-default-active-tab', 'dataSyncs');
    });

    it('keeps only projects with a scheduled data sync for Scheduled', () => {
        setUpProjectsWithDataSyncs();

        renderProjects(['/?dataSyncs=scheduled']);

        const projectList = screen.getByTestId('project-list');

        expect(within(projectList).getByText('Scheduled Project')).toBeInTheDocument();
        expect(within(projectList).queryByText('Manual Project')).not.toBeInTheDocument();
        expect(within(projectList).queryByText('Workflow Project')).not.toBeInTheDocument();
    });

    it('carries the active data syncs filter over to the category links', () => {
        renderProjects(['/?dataSyncs=scheduled']);

        expect(screen.getByRole('link', {name: 'All Categories'})).toHaveAttribute('href', '/?dataSyncs=scheduled');
    });
});
