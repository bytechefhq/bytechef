import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import useAutomationExecutionsSheetStore from '@/ee/pages/embedded/automations/stores/useAutomationExecutionsSheetStore';
import {AutomationProjectConfigurationsQuery} from '@/shared/middleware/graphql';
import {act, resetAll, screen, userEvent, waitFor, windowResizeObserver, within} from '@/shared/util/test-utils';
import {render} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import AutomationProjectConfigurationListItem from '../AutomationProjectConfigurationListItem';

const mocks = vi.hoisted(() => ({
    deleteImpact: {connectedUserCount: 3, referenceWorkflowCount: 2} as
        {connectedUserCount: number; referenceWorkflowCount: number} | undefined,
    deleteImpactError: false,
    deleteMutate: vi.fn(),
    deleteMutationOptions: undefined as {onSuccess?: () => void} | undefined,
    deletePending: false,
    deniedScopes: new Set<string>(),
    edition: 'EE',
    enableConfigurationMutate: vi.fn(),
    enableWorkflowMutate: vi.fn(),
    environmentsResult: {
        data: {
            environments: [
                {id: '0', name: 'Development'},
                {id: '1', name: 'Staging'},
            ],
        },
    } as {data: {environments: {id: string; name: string}[]} | undefined},
    invalidateQueries: vi.fn(),
    promotionDialogProps: [] as Record<string, unknown>[],
    tenantAdmin: true,
}));

vi.mock('@/shared/stores/useApplicationInfoStore', () => ({
    useApplicationInfoStore: (selector: (state: Record<string, unknown>) => unknown) =>
        selector({application: {edition: mocks.edition}}),
}));

vi.mock('@/ee/shared/components/environment-promotion/EnvironmentPromotionDialog', () => ({
    default: (props: Record<string, unknown>) => {
        mocks.promotionDialogProps.push(props);

        return <div data-testid="environment-promotion-dialog" />;
    },
}));

vi.mock('@/shared/hooks/useIsTenantAdmin', () => ({
    useIsTenantAdmin: () => mocks.tenantAdmin,
}));

vi.mock('@/shared/hooks/useHasEmbeddedScope', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/hooks/useHasEmbeddedScope')>()),
    useHasEmbeddedScope: (scope: string) => !mocks.deniedScopes.has(scope),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useAutomationProjectConfigurationConnectedUsersQuery: () => ({data: undefined}),
    useAutomationProjectConfigurationDeleteImpactQuery: (_variables: unknown, options?: {enabled?: boolean}) => ({
        data:
            options?.enabled && mocks.deleteImpact
                ? {automationProjectConfigurationDeleteImpact: mocks.deleteImpact}
                : undefined,
        isError: mocks.deleteImpactError,
    }),
    useDeleteAutomationProjectConfigurationMutation: (options?: {onSuccess?: () => void}) => {
        mocks.deleteMutationOptions = options;

        return {isPending: mocks.deletePending, mutate: mocks.deleteMutate};
    },
    useEnableAutomationProjectConfigurationMutation: () => ({
        isPending: false,
        mutate: mocks.enableConfigurationMutate,
    }),
    useEnableAutomationProjectConfigurationWorkflowMutation: () => ({
        isPending: false,
        mutate: mocks.enableWorkflowMutate,
    }),
    useEnvironmentsQuery: () => mocks.environmentsResult,
}));

vi.mock('@/shared/components/workflow/WorkflowTriggerAndComponentsRow', () => ({
    default: () => null,
}));

vi.mock('@tanstack/react-query', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@tanstack/react-query')>()),
    useQueryClient: () => ({invalidateQueries: mocks.invalidateQueries}),
}));

type AutomationProjectConfigurationType =
    AutomationProjectConfigurationsQuery['automationProjectConfigurations'][number];

const configuration: AutomationProjectConfigurationType = {
    automationHubVisible: true,
    connectedUserCount: 0,
    enabled: false,
    environmentId: '2',
    id: 'configuration-1',
    lastExecutionDate: null,
    lastModifiedDate: null,
    name: 'STAGING',
    permissionExpression: null,
    projectId: 'project-1',
    projectVersion: 2,
    workflows: [
        {
            awaitedInputLabels: [],
            enabled: true,
            label: 'Mailer',
            lastExecutionDate: null,
            providedConnections: null,
            providedInputs: null,
            workflowId: 'pinned-wf-1',
            workflowUuid: 'wf-1',
        },
    ],
};

const project = {
    categoryId: null,
    codeWorkflowDraftPublishable: null,
    codeWorkflowLanguage: null,
    codeWorkflowProject: false,
    configurationCount: 0,
    description: null,
    id: 'project-1',
    lastPublishedDate: null,
    lastPublishedVersion: 2,
    name: 'Mail Project',
    permissionExpression: null,
    published: true,
    tagIds: [],
    unpublishedChanges: false,
    version: 3,
    workflowTemplates: [
        {
            components: [],
            description: null,
            label: 'Mailer',
            lastExecutionDate: null,
            lastModifiedDate: null,
            multipleCopiesAllowed: false,
            permissionExpression: null,
            referencesAllowed: true,
            triggers: [],
            workflowId: 'draft-wf-1',
            workflowUuid: 'wf-1',
        },
    ],
};

const renderItem = (
    overrides: {
        configuration?: typeof configuration;
        onEdit?: () => void;
        configurations?: (typeof configuration)[];
        onUpdateVersion?: () => void;
        project?: typeof project;
        showProjectName?: boolean;
    } = {}
) =>
    render(
        <TooltipProvider>
            <AutomationProjectConfigurationListItem
                configuration={overrides.configuration ?? configuration}
                configurations={overrides.configurations}
                onEdit={overrides.onEdit ?? vi.fn()}
                onUpdateVersion={overrides.onUpdateVersion ?? vi.fn()}
                project={overrides.project ?? project}
                showProjectName={overrides.showProjectName}
            />
        </TooltipProvider>
    );

describe('AutomationProjectConfigurationListItem', () => {
    beforeEach(() => {
        mocks.deniedScopes.clear();

        windowResizeObserver();

        mocks.deleteImpact = {connectedUserCount: 3, referenceWorkflowCount: 2};
        mocks.deleteImpactError = false;
        mocks.deleteMutationOptions = undefined;
        mocks.deletePending = false;
        mocks.edition = 'EE';
        mocks.promotionDialogProps = [];
        mocks.tenantAdmin = true;
        mocks.environmentsResult = {
            data: {
                environments: [
                    {id: '0', name: 'Development'},
                    {id: '1', name: 'Staging'},
                ],
            },
        };

        useAutomationExecutionsSheetStore.setState({
            automationExecutionsSheetOpen: false,
            environmentId: undefined,
            projectName: undefined,
            workflow: undefined,
        });
    });

    afterEach(() => {
        resetAll();
        vi.clearAllMocks();
    });

    it("opens the workflow's executions for the configuration's environment on click", async () => {
        const user = userEvent.setup();

        renderItem();

        await user.click(await screen.findByRole('button', {name: 'Mailer'}));

        const state = useAutomationExecutionsSheetStore.getState();

        expect(state.automationExecutionsSheetOpen).toBe(true);
        expect(state.environmentId).toBe(2);
        expect(state.projectName).toBe('Mail Project');
        expect(state.workflow).toEqual({label: 'Mailer', workflowId: 'pinned-wf-1', workflowUuid: 'wf-1'});
    });

    it('opens the executions of a pinned workflow the latest draft no longer has', async () => {
        const user = userEvent.setup();

        renderItem({project: {...project, workflowTemplates: []}});

        await user.click(await screen.findByRole('button', {name: 'Mailer'}));

        const state = useAutomationExecutionsSheetStore.getState();

        expect(state.automationExecutionsSheetOpen).toBe(true);
        expect(state.workflow).toEqual({label: 'Mailer', workflowId: 'pinned-wf-1', workflowUuid: 'wf-1'});
    });

    it('starts expanded and collapses and expands the workflows when the row is clicked', async () => {
        const user = userEvent.setup();

        renderItem();

        expect(screen.getByRole('button', {name: 'Mailer'})).toBeInTheDocument();

        await user.click(screen.getByText('STAGING'));

        expect(screen.queryByRole('button', {name: 'Mailer'})).not.toBeInTheDocument();

        await user.click(screen.getByText('STAGING'));

        expect(screen.getByRole('button', {name: 'Mailer'})).toBeInTheDocument();
    });

    it('shows the newer version hint when the project published a later version', () => {
        renderItem({project: {...project, lastPublishedVersion: 3}});

        expect(screen.getByText('V2')).toBeInTheDocument();
        expect(screen.getByText('Newer version available')).toBeInTheDocument();
        expect(screen.getByText('Newer version available')).not.toHaveClass('border-stroke-warning-primary');
    });

    it('does not show the newer version hint when the configuration is current', () => {
        renderItem();

        expect(screen.queryByText('Newer version available')).not.toBeInTheDocument();
    });

    it('toggles the configuration', async () => {
        const user = userEvent.setup();

        renderItem();

        mocks.enableConfigurationMutate.mockImplementation((_variables, options: {onSuccess: () => void}) =>
            options.onSuccess()
        );

        await user.click(screen.getByRole('switch', {name: 'Enable Configuration'}));

        expect(mocks.enableConfigurationMutate.mock.calls[0][0]).toEqual({enable: true, id: 'configuration-1'});
        expect(mocks.invalidateQueries).toHaveBeenCalledWith({queryKey: ['automationProjectConfigurations']});
        expect(mocks.invalidateQueries).toHaveBeenCalledWith({queryKey: ['automationProjects']});
    });

    it('offers editing and updating the project version as separate actions', async () => {
        const user = userEvent.setup();

        const onEdit = vi.fn();
        const onUpdateVersion = vi.fn();

        renderItem({onEdit, onUpdateVersion});

        await user.click(screen.getByRole('button', {name: 'Configuration Actions'}));
        await user.click(await screen.findByRole('menuitem', {name: 'Change Project Version'}));

        expect(onUpdateVersion).toHaveBeenCalledWith(configuration);
        expect(onEdit).not.toHaveBeenCalled();

        await user.click(screen.getByRole('button', {name: 'Configuration Actions'}));
        await user.click(await screen.findByRole('menuitem', {name: 'Edit Configuration'}));

        expect(onEdit).toHaveBeenCalledWith(configuration);
        expect(onUpdateVersion).toHaveBeenCalledTimes(1);
    });

    it('states how many workflows and users deleting the configuration removes', async () => {
        const user = userEvent.setup();

        renderItem();

        await user.click(screen.getByRole('button', {name: 'Configuration Actions'}));
        await user.click(await screen.findByRole('menuitem', {name: 'Delete Configuration'}));

        expect(
            await screen.findByText('This deletes 2 workflows of 3 users. Copies keep working. This cannot be undone.')
        ).toBeInTheDocument();
        expect(screen.queryByText(/paused/)).not.toBeInTheDocument();
    });

    it('shows the configuration name without the environment', () => {
        renderItem();

        expect(screen.getByText('STAGING')).toBeInTheDocument();
        expect(screen.queryByText('Staging')).not.toBeInTheDocument();
    });

    it('shows the project name when asked to', () => {
        renderItem({showProjectName: true});

        expect(screen.getByText('Mail Project')).toBeInTheDocument();
        expect(document.querySelector('svg.lucide-folder')).toBeInTheDocument();
    });

    it('hides the project name by default', () => {
        renderItem();

        expect(screen.queryByText('Mail Project')).not.toBeInTheDocument();
        expect(document.querySelector('svg.lucide-folder')).not.toBeInTheDocument();
    });

    it('does not show the connected user count', () => {
        renderItem({configuration: {...configuration, connectedUserCount: 3}});

        expect(screen.queryByText('3 users')).not.toBeInTheDocument();
    });

    it('orders the menu as Edit, Change Project Version, Move Users, Promote, separator, Delete', async () => {
        const user = userEvent.setup();

        renderItem();

        await user.click(screen.getByRole('button', {name: 'Configuration Actions'}));

        const menu = await screen.findByRole('menu');

        const entries = Array.from(menu.querySelectorAll('[role="menuitem"], [role="separator"]'));

        expect(entries.map((entry) => entry.getAttribute('aria-label') || entry.getAttribute('role'))).toEqual([
            'Edit Configuration',
            'Change Project Version',
            'Move Users',
            'menuitem',
            'separator',
            'Delete Configuration',
        ]);
        expect(within(menu).getByText('Move Users…')).toBeInTheDocument();
        expect(within(menu).getByText('Promote to environment…')).toBeInTheDocument();
    });

    it('disables Move Users with a tooltip when there is no other configuration in the environment', async () => {
        const user = userEvent.setup();

        renderItem({configurations: [{...configuration, environmentId: '1', id: 'other'}]});

        await user.click(screen.getByRole('button', {name: 'Configuration Actions'}));

        const moveUsersItem = await screen.findByRole('menuitem', {name: 'Move Users'});

        expect(moveUsersItem).toHaveAttribute('aria-disabled', 'true');

        await user.hover(moveUsersItem.parentElement as HTMLElement);

        expect((await screen.findAllByText('No other configuration in this environment')).length).toBeGreaterThan(0);
    });

    it('does not offer the configuration itself as a move target', async () => {
        const user = userEvent.setup();

        renderItem({configuration: {...configuration, connectedUserCount: 2}, configurations: [configuration]});

        await user.click(screen.getByRole('button', {name: 'Configuration Actions'}));

        expect(await screen.findByRole('menuitem', {name: 'Move Users'})).toHaveAttribute('aria-disabled', 'true');
    });

    it('disables Move Users with a tooltip when the configuration has no connected users', async () => {
        const user = userEvent.setup();

        renderItem({
            configuration: {...configuration, connectedUserCount: 0},
            configurations: [{...configuration, id: 'other', name: 'BETA'}],
        });

        await user.click(screen.getByRole('button', {name: 'Configuration Actions'}));

        const moveUsersItem = await screen.findByRole('menuitem', {name: 'Move Users'});

        expect(moveUsersItem).toHaveAttribute('aria-disabled', 'true');

        await user.hover(moveUsersItem.parentElement as HTMLElement);

        expect((await screen.findAllByText('No connected users on this configuration')).length).toBeGreaterThan(0);
    });

    it('keeps delete confirmation disabled until the impact has loaded', async () => {
        const user = userEvent.setup();

        mocks.deleteImpact = undefined;

        renderItem();

        await user.click(screen.getByRole('button', {name: 'Configuration Actions'}));
        await user.click(await screen.findByRole('menuitem', {name: 'Delete Configuration'}));

        const alertDialog = await screen.findByRole('alertdialog');

        expect(within(alertDialog).getByRole('button', {name: 'Delete'})).toBeDisabled();
    });

    it('keeps delete confirmation disabled and explains when the impact fails to load', async () => {
        const user = userEvent.setup();

        mocks.deleteImpact = undefined;
        mocks.deleteImpactError = true;

        renderItem();

        await user.click(screen.getByRole('button', {name: 'Configuration Actions'}));
        await user.click(await screen.findByRole('menuitem', {name: 'Delete Configuration'}));

        const alertDialog = await screen.findByRole('alertdialog');

        expect(within(alertDialog).getByText('Could not load what this deletes.')).toBeInTheDocument();
        expect(within(alertDialog).getByRole('button', {name: 'Delete'})).toBeDisabled();
    });

    it('enables Move Users when another configuration shares the environment', async () => {
        const user = userEvent.setup();

        renderItem({
            configuration: {...configuration, connectedUserCount: 2},
            configurations: [configuration, {...configuration, id: 'other', name: 'BETA'}],
        });

        await user.click(screen.getByRole('button', {name: 'Configuration Actions'}));

        expect(await screen.findByRole('menuitem', {name: 'Move Users'})).not.toHaveAttribute('aria-disabled', 'true');
    });

    it('shows the hidden from hub badge when the configuration is not visible in the hub', () => {
        renderItem({configuration: {...configuration, automationHubVisible: false}});

        expect(screen.getByText('Hidden from hub')).toBeInTheDocument();
    });

    it('does not show the hidden from hub badge when the configuration is visible in the hub', () => {
        renderItem();

        expect(screen.queryByText('Hidden from hub')).not.toBeInTheDocument();
    });

    it('keeps the delete confirmation open until the configuration is deleted', async () => {
        const user = userEvent.setup();

        renderItem();

        await user.click(screen.getByRole('button', {name: 'Configuration Actions'}));
        await user.click(await screen.findByRole('menuitem', {name: 'Delete Configuration'}));

        expect(mocks.deleteMutate).not.toHaveBeenCalled();

        const alertDialog = await screen.findByRole('alertdialog');

        await user.click(within(alertDialog).getByRole('button', {name: 'Delete'}));

        expect(mocks.deleteMutate).toHaveBeenCalledWith({id: 'configuration-1'});
        expect(screen.getByRole('alertdialog')).toBeInTheDocument();

        act(() => {
            mocks.deleteMutationOptions?.onSuccess?.();
        });

        await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument());

        expect(mocks.invalidateQueries).toHaveBeenCalledWith({queryKey: ['automationProjectConfigurations']});
        expect(mocks.invalidateQueries).toHaveBeenCalledWith({queryKey: ['automationProjects']});
    });

    it('disables the delete confirmation while the configuration is being deleted', async () => {
        const user = userEvent.setup();

        mocks.deletePending = true;

        renderItem();

        await user.click(screen.getByRole('button', {name: 'Configuration Actions'}));
        await user.click(await screen.findByRole('menuitem', {name: 'Delete Configuration'}));

        const alertDialog = await screen.findByRole('alertdialog');

        expect(within(alertDialog).getByRole('button', {name: 'Delete'})).toBeDisabled();
        expect(within(alertDialog).getByRole('button', {name: 'Cancel'})).toBeDisabled();
    });

    it('shows when the configuration last executed', () => {
        const lastExecutionDate = new Date('2026-10-01T10:15:00Z');

        renderItem({configuration: {...configuration, lastExecutionDate: lastExecutionDate.toISOString()}});

        expect(
            screen.getByText(
                `Executed at ${lastExecutionDate.toLocaleDateString()} ${lastExecutionDate.toLocaleTimeString()}`
            )
        ).toBeInTheDocument();
    });

    it('toggles a workflow of the configuration', async () => {
        const user = userEvent.setup();

        renderItem();

        mocks.enableWorkflowMutate.mockImplementation((_variables, options: {onSuccess: () => void}) =>
            options.onSuccess()
        );

        await user.click(await screen.findByRole('switch', {name: 'Enable Mailer'}));

        expect(mocks.enableWorkflowMutate.mock.calls[0][0]).toEqual({
            enable: false,
            id: 'configuration-1',
            workflowUuid: 'wf-1',
        });
        expect(mocks.invalidateQueries).toHaveBeenCalledWith({queryKey: ['automationProjectConfigurations']});
    });

    it('offers no configuration actions and disables the toggle without edit and delete scopes', () => {
        mocks.deniedScopes = new Set([
            'INTEGRATION_INSTANCE_CONFIGURATION_DELETE',
            'INTEGRATION_INSTANCE_CONFIGURATION_EDIT',
        ]);

        renderItem();

        expect(screen.getByRole('switch', {name: 'Enable Configuration'})).toBeDisabled();
        expect(screen.queryByRole('button', {name: 'Configuration Actions'})).not.toBeInTheDocument();
    });

    it('offers only Delete with the delete scope alone', async () => {
        mocks.deniedScopes = new Set(['INTEGRATION_INSTANCE_CONFIGURATION_EDIT']);

        renderItem();

        await userEvent.setup().click(screen.getByRole('button', {name: 'Configuration Actions'}));

        expect((await screen.findAllByRole('menuitem')).map((item) => item.textContent)).toEqual(['Delete']);
    });

    it('hides Move Users without the connected user view scope', async () => {
        mocks.deniedScopes = new Set(['CONNECTED_USER_VIEW']);

        renderItem();

        await userEvent.setup().click(screen.getByRole('button', {name: 'Configuration Actions'}));

        expect(await screen.findByRole('menuitem', {name: 'Edit Configuration'})).toBeInTheDocument();
        expect(screen.queryByRole('menuitem', {name: 'Move Users'})).not.toBeInTheDocument();
    });

    it('hides Promote to environment from a member who is not a tenant admin', async () => {
        const user = userEvent.setup();

        mocks.tenantAdmin = false;

        renderItem();

        await user.click(screen.getByRole('button', {name: 'Configuration Actions'}));

        expect(screen.getByRole('menuitem', {name: 'Edit Configuration'})).toBeInTheDocument();
        expect(screen.queryByRole('menuitem', {name: /Promote to environment/})).not.toBeInTheDocument();
    });

    it('shows Promote to environment when there are two or more environments', async () => {
        const user = userEvent.setup();

        renderItem();

        await user.click(screen.getByRole('button', {name: 'Configuration Actions'}));

        expect(screen.getByRole('menuitem', {name: 'Promote to environment… Beta'})).toBeInTheDocument();
    });

    it('hides Promote to environment when there is only one environment', async () => {
        const user = userEvent.setup();

        mocks.environmentsResult = {data: {environments: [{id: '0', name: 'Development'}]}};

        renderItem();

        await user.click(screen.getByRole('button', {name: 'Configuration Actions'}));

        expect(screen.queryByRole('menuitem', {name: 'Promote to environment… Beta'})).not.toBeInTheDocument();
    });

    it('opens the promotion dialog for the configuration', async () => {
        const user = userEvent.setup();

        renderItem();

        expect(screen.queryByTestId('environment-promotion-dialog')).not.toBeInTheDocument();

        await user.click(screen.getByRole('button', {name: 'Configuration Actions'}));
        await user.click(screen.getByRole('menuitem', {name: 'Promote to environment… Beta'}));

        expect(await screen.findByTestId('environment-promotion-dialog')).toBeInTheDocument();

        expect(mocks.promotionDialogProps[0]).toMatchObject({
            resourceType: 'AUTOMATION_CONFIGURATION',
            sourceEnvironmentId: 2,
            sourceId: 'configuration-1',
            sourceName: 'STAGING',
            targetListPath: '/embedded/automation-configurations',
        });
    });
});
