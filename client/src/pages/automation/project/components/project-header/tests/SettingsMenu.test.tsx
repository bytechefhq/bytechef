import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import SettingsMenu from '@/pages/automation/project/components/project-header/components/settings-menu/SettingsMenu';
import {AUTHORITIES} from '@/shared/constants';
import {EditionType, applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {UpdateWorkflowMutationType} from '@/shared/types';
import {render, screen, userEvent, waitFor} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {MemoryRouter, Route, Routes} from 'react-router-dom';
import {afterEach, expect, it, vi} from 'vitest';

vi.mock('@/ee/pages/automation/project/components/OrganizationTemplatePublishDialog', () => ({
    default: ({onClose, ...props}: {onClose: () => void}) => (
        <div>
            <span>{`Organization template dialog ${JSON.stringify(props)}`}</span>

            <input aria-label="Template description" />

            <button onClick={onClose} type="button">
                Close organization template dialog
            </button>
        </div>
    ),
}));

const mockProject = {
    id: 1,
    name: 'Test Project',
    workspaceId: 1,
};

const mockWorkflow = {
    id: '1',
    label: 'Test Workflow',
    workflowUuid: 'workflow-uuid',
};

const mockUpdateWorkflowMutation = vi.fn().mockResolvedValue(undefined);

const createTestQueryClient = () =>
    new QueryClient({
        defaultOptions: {
            queries: {
                retry: false,
            },
        },
    });

const queryClient = createTestQueryClient();

afterEach(() => {
    queryClient.clear();
    applicationInfoStore.setState({application: null});
    authenticationStore.getState().reset();
});

const renderSettingsMenu = (projectOverrides = {}, workflowOverrides: object | null = {}) => {
    const getSettingsMenu = (projectOverrides = {}, workflowOverrides: object | null = {}) => (
        <MemoryRouter>
            <QueryClientProvider client={queryClient}>
                <TooltipProvider>
                    <Routes>
                        <Route
                            element={
                                <SettingsMenu
                                    project={{...mockProject, ...projectOverrides}}
                                    updateWorkflowMutation={
                                        mockUpdateWorkflowMutation as unknown as UpdateWorkflowMutationType
                                    }
                                    workflow={workflowOverrides ? {...mockWorkflow, ...workflowOverrides} : undefined}
                                />
                            }
                            path="/"
                        />

                        <Route
                            element={<div>Project templates</div>}
                            path="/automation/projects/:projectId/templates"
                        />
                    </Routes>
                </TooltipProvider>
            </QueryClientProvider>
        </MemoryRouter>
    );

    const {rerender} = render(getSettingsMenu(projectOverrides, workflowOverrides));

    return {
        rerenderSettingsMenu: (projectOverrides = {}, workflowOverrides = {}) =>
            rerender(getSettingsMenu(projectOverrides, workflowOverrides)),
    };
};

it('should open the settings dropdown menu on click of a settings button', async () => {
    renderSettingsMenu();

    expect(screen.getByLabelText('Settings')).toBeInTheDocument();

    expect(screen.queryByLabelText('Workflow tab')).not.toBeInTheDocument();

    await userEvent.click(screen.getByLabelText('Settings'));

    await waitFor(() => {
        expect(screen.getByRole('menuitem', {name: 'Edit'})).toBeInTheDocument();

        expect(screen.getByLabelText('Workflow tab')).toBeInTheDocument();

        expect(screen.getByLabelText('Project tab')).toBeInTheDocument();
    });
});

it('should move focus through the Workflow tab menu items with the arrow keys', async () => {
    renderSettingsMenu();

    await userEvent.click(screen.getByLabelText('Settings'));

    await userEvent.keyboard('{ArrowDown}');

    expect(screen.getByRole('menuitem', {name: 'Edit'})).toHaveFocus();

    await userEvent.keyboard('{ArrowDown}');

    expect(screen.getByRole('menuitem', {name: 'Duplicate'})).toHaveFocus();
});

it('should list the Project tab menu items in order with Delete styled as destructive', async () => {
    renderSettingsMenu();

    await userEvent.click(screen.getByLabelText('Settings'));

    await userEvent.click(screen.getByLabelText('Project tab'));

    expect(screen.getAllByRole('menuitem').map((menuItem) => menuItem.textContent)).toEqual([
        'Edit',
        'Duplicate',
        'Share',
        'Export',
        'New Workflow',
        'Workflow from Template',
        'Import Workflow',
        'Import n8n Workflow',
        'Project History',
        'Delete',
    ]);
    expect(screen.getByRole('menuitem', {name: 'Delete'})).toHaveClass('text-content-destructive-primary');
});

it('should open project tab on click', async () => {
    renderSettingsMenu();

    expect(screen.queryByLabelText('Workflow tab')).not.toBeInTheDocument();

    await userEvent.click(screen.getByLabelText('Settings'));

    expect(screen.queryByRole('menuitem', {name: 'Project History'})).not.toBeInTheDocument();

    await userEvent.click(screen.getByLabelText('Project tab'));

    await waitFor(() => {
        expect(screen.getByRole('menuitem', {name: 'Project History'})).toBeInTheDocument();
    });
});

it('should close the dropdown on click of a button inside the Workflow tab', async () => {
    renderSettingsMenu();

    expect(screen.queryByLabelText('Workflow tab')).not.toBeInTheDocument();

    await userEvent.click(screen.getByLabelText('Settings'));

    expect(screen.getByLabelText('Workflow tab')).toBeInTheDocument();

    await userEvent.click(screen.getByRole('menuitem', {name: 'Export'}));

    await waitFor(() => {
        expect(screen.queryByLabelText('Workflow tab')).not.toBeInTheDocument();
    });
});

it('should close the dropdown on click of a button inside the Project tab', async () => {
    renderSettingsMenu();

    expect(screen.queryByLabelText('Project tab')).not.toBeInTheDocument();

    await userEvent.click(screen.getByLabelText('Settings'));

    expect(screen.getByLabelText('Project tab')).toBeInTheDocument();

    await userEvent.click(screen.getByLabelText('Project tab'));

    await userEvent.click(screen.getByRole('menuitem', {name: 'Project History'}));

    await waitFor(() => {
        expect(screen.queryByLabelText('Project tab')).not.toBeInTheDocument();
    });
});

it('should close the delete workflow dialog without deleting when cancelled', async () => {
    renderSettingsMenu();

    await userEvent.click(screen.getByLabelText('Settings'));

    await userEvent.click(screen.getByRole('menuitem', {name: 'Delete'}));

    expect(screen.getByRole('alertdialog')).toHaveAccessibleDescription(
        'This action cannot be undone. This will permanently delete the workflow.'
    );

    await userEvent.click(screen.getByRole('button', {name: 'Cancel'}));

    await waitFor(() => {
        expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
    });
});

it('should close the delete project dialog without deleting when cancelled', async () => {
    renderSettingsMenu();

    await userEvent.click(screen.getByLabelText('Settings'));

    await userEvent.click(screen.getByLabelText('Project tab'));

    await userEvent.click(screen.getByRole('menuitem', {name: 'Delete'}));

    expect(screen.getByRole('button', {name: 'Confirm Project Deletion'})).toBeInTheDocument();

    await userEvent.click(screen.getByRole('button', {name: 'Cancel'}));

    await waitFor(() => {
        expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
    });
});

it('should open the create workflow dialog from the Project tab', async () => {
    renderSettingsMenu();

    await userEvent.click(screen.getByLabelText('Settings'));

    await userEvent.click(screen.getByLabelText('Project tab'));

    await userEvent.click(screen.getByRole('menuitem', {name: 'New Workflow'}));

    expect(await screen.findByRole('dialog', {name: 'Create Workflow'})).toBeInTheDocument();
});

it('should open the project templates page from the Project tab', async () => {
    renderSettingsMenu();

    await userEvent.click(screen.getByLabelText('Settings'));

    await userEvent.click(screen.getByLabelText('Project tab'));

    await userEvent.click(screen.getByRole('menuitem', {name: 'Workflow from Template'}));

    expect(await screen.findByText('Project templates')).toBeInTheDocument();
});

it('should open the workflow file picker from the Project tab', async () => {
    const inputClickSpy = vi.spyOn(HTMLInputElement.prototype, 'click').mockImplementation(() => {});

    renderSettingsMenu();

    await userEvent.click(screen.getByLabelText('Settings'));

    await userEvent.click(screen.getByLabelText('Project tab'));

    await userEvent.click(screen.getByRole('menuitem', {name: 'Import Workflow'}));

    expect(inputClickSpy).toHaveBeenCalledTimes(1);
    expect((inputClickSpy.mock.contexts[0] as HTMLInputElement).accept).toBe('.json,.yaml,.yml');

    inputClickSpy.mockRestore();
});

const signIn = (authority: string, edition: EditionType) => {
    applicationInfoStore.setState({application: {edition}});
    authenticationStore.setState({
        account: {activated: true, authorities: [authority], login: 'user'},
        authenticated: true,
    });
};

it.each([
    {
        props: {defaultName: 'Test Workflow', projectId: 1, type: 'WORKFLOW', workflowUuid: 'workflow-uuid'},
        tab: 'Workflow tab',
    },
    {props: {defaultName: 'Test Project', projectId: 1, type: 'PROJECT'}, tab: 'Project tab'},
])('should open and close the organization template dialog from the $tab', async ({props, tab}) => {
    signIn(AUTHORITIES.ADMIN, EditionType.EE);
    renderSettingsMenu();

    await userEvent.click(screen.getByLabelText('Settings'));
    await userEvent.click(screen.getByLabelText(tab));
    await userEvent.click(screen.getByRole('menuitem', {name: 'Publish to organization…'}));

    expect(await screen.findByText(`Organization template dialog ${JSON.stringify(props)}`)).toBeInTheDocument();

    await userEvent.click(screen.getByRole('button', {name: 'Close organization template dialog'}));

    expect(screen.queryByText(/Organization template dialog/)).not.toBeInTheDocument();
});

it('should offer only the project as an organization template in a code workflow project', async () => {
    signIn(AUTHORITIES.ADMIN, EditionType.EE);
    renderSettingsMenu({codeWorkflow: true});

    await userEvent.click(screen.getByLabelText('Settings'));
    await userEvent.click(screen.getByRole('menuitem', {name: 'Publish to organization…'}));

    expect(await screen.findByText(/"type":"PROJECT"/)).toBeInTheDocument();
});

it.each([
    {authority: AUTHORITIES.ADMIN, edition: EditionType.CE},
    {authority: AUTHORITIES.USER, edition: EditionType.EE},
])('should not offer organization templates to $authority in $edition', async ({authority, edition}) => {
    signIn(authority, edition);
    renderSettingsMenu();

    await userEvent.click(screen.getByLabelText('Settings'));

    for (const tab of ['Workflow tab', 'Project tab']) {
        await userEvent.click(screen.getByLabelText(tab));

        expect(screen.getByRole('menuitem', {name: 'Edit'})).toBeInTheDocument();
        expect(screen.queryByRole('menuitem', {name: 'Publish to organization…'})).not.toBeInTheDocument();
    }
});

it.each([
    {change: 'workflow', project: {}, tab: 'Workflow tab'},
    {change: 'project', project: {id: 2, name: 'Other Project'}, tab: 'Workflow tab'},
    {change: 'project', project: {id: 2, name: 'Other Project'}, tab: 'Project tab'},
])('should drop the dialog opened from the $tab when the $change changes', async ({project, tab}) => {
    signIn(AUTHORITIES.ADMIN, EditionType.EE);

    const {rerenderSettingsMenu} = renderSettingsMenu();

    const openDialog = async () => {
        await userEvent.click(screen.getByLabelText('Settings'));
        await userEvent.click(screen.getByLabelText(tab));
        await userEvent.click(screen.getByRole('menuitem', {name: 'Publish to organization…'}));
    };

    await openDialog();
    await userEvent.type(await screen.findByLabelText('Template description'), 'Details of the first source');

    rerenderSettingsMenu(project, {id: '2', label: 'Other Workflow', workflowUuid: 'other-uuid'});

    await waitFor(() => expect(screen.queryByText(/Organization template dialog/)).not.toBeInTheDocument());

    await openDialog();

    expect(await screen.findByLabelText('Template description')).toHaveValue('');
});

it.each([
    {change: 'another workflow is opened', initialWorkflow: {}},
    {change: 'the workflow is loaded first', initialWorkflow: null},
])('should keep the project dialog open when $change', async ({initialWorkflow}) => {
    signIn(AUTHORITIES.ADMIN, EditionType.EE);

    const {rerenderSettingsMenu} = renderSettingsMenu({}, initialWorkflow);

    await userEvent.click(screen.getByLabelText('Settings'));

    if (initialWorkflow) {
        await userEvent.click(screen.getByLabelText('Project tab'));
    }

    await userEvent.click(screen.getByRole('menuitem', {name: 'Publish to organization…'}));
    await userEvent.type(await screen.findByLabelText('Template description'), 'Edited');

    rerenderSettingsMenu({}, {id: '2', label: 'Other Workflow', workflowUuid: 'other-uuid'});

    expect(screen.getByLabelText('Template description')).toHaveValue('Edited');
});

it('should keep the dialog open when the same workflow is loaded again', async () => {
    signIn(AUTHORITIES.ADMIN, EditionType.EE);

    const {rerenderSettingsMenu} = renderSettingsMenu();

    await userEvent.click(screen.getByLabelText('Settings'));
    await userEvent.click(screen.getByRole('menuitem', {name: 'Publish to organization…'}));
    await userEvent.type(await screen.findByLabelText('Template description'), 'Edited');

    rerenderSettingsMenu({}, {id: '2'});

    expect(screen.getByLabelText('Template description')).toHaveValue('Edited');
});
