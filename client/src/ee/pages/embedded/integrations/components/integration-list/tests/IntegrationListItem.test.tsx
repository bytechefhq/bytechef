import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {Collapsible} from '@/components/ui/collapsible';
import IntegrationListItem from '@/ee/pages/embedded/integrations/components/integration-list/IntegrationListItem';
import {IntegrationListItemTabType} from '@/ee/pages/embedded/integrations/components/integration-list/IntegrationListItemTabs';
import {
    Integration,
    IntegrationInstanceConfiguration,
    IntegrationStatus,
} from '@/ee/shared/middleware/embedded/configuration';
import {act, fireEvent, render, resetAll, screen, userEvent, windowResizeObserver} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

vi.mock('@/shared/hooks/useHasEmbeddedScope', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/hooks/useHasEmbeddedScope')>()),
    useHasEmbeddedScope: (scope: string) => !hoisted.deniedScopes.has(scope),
}));

const hoisted = vi.hoisted(() => ({
    configurationDialogOnSuccess: {current: undefined as ((id: number) => void) | undefined},
    deniedScopes: new Set<string>(),
    navigate: vi.fn(),
    onTabChange: vi.fn(),
}));

vi.mock('@tanstack/react-query', async () => {
    const actual = await vi.importActual('@tanstack/react-query');

    return {
        ...actual,
        useQueryClient: () => ({invalidateQueries: vi.fn(), removeQueries: vi.fn()}),
    };
});

vi.mock('react-router-dom', () => ({
    Link: ({children, to, ...props}: React.AnchorHTMLAttributes<HTMLAnchorElement> & {to: string}) => (
        <a href={to} {...props}>
            {children}
        </a>
    ),
    useNavigate: () => hoisted.navigate,
    useSearchParams: () => [new URLSearchParams(''), vi.fn()],
}));

vi.mock('@/ee/shared/mutations/embedded/integrations.mutations', () => ({
    useDeleteIntegrationMutation: () => ({isPending: false, mutate: vi.fn()}),
    useUpdateIntegrationTagsMutation: () => ({mutate: vi.fn()}),
}));

vi.mock('@/ee/pages/embedded/integrations/components/integration-list/useIntegrationComponentElements', () => ({
    default: () => ({actions: undefined, isError: false, isLoading: false, refetch: vi.fn(), tools: undefined}),
}));

vi.mock('@/ee/shared/mutations/embedded/workflows.mutations', () => ({
    useCreateIntegrationWorkflowMutation: () => ({mutate: vi.fn()}),
}));

vi.mock('@/ee/shared/queries/embedded/integrationCategories.queries', () => ({
    IntegrationCategoryKeys: {integrationCategories: ['integrationCategories']},
}));

vi.mock('@/ee/shared/queries/embedded/integrationTags.quries', () => ({
    IntegrationTagKeys: {integrationTags: ['integrationTags']},
}));

vi.mock('@/ee/shared/queries/embedded/integrations.queries', () => ({
    IntegrationKeys: {integration: (id: number) => ['integration', id], integrations: ['integrations']},
}));

vi.mock('@/shared/queries/automation/workflows.queries', () => ({
    useGetWorkflowQuery: () => ({data: null}),
}));

vi.mock('@/shared/hooks/useAnalytics', () => ({
    useAnalytics: () => ({
        captureIntegrationWorkflowCreated: vi.fn(),
        captureIntegrationWorkflowImported: vi.fn(),
    }),
}));

vi.mock('@/shared/components/TagList', () => ({
    default: () => <div data-testid="tag-list" />,
}));

vi.mock('@/shared/components/workflow/WorkflowDialog', () => ({
    default: () => <div data-testid="workflow-dialog" />,
}));

vi.mock('@/ee/pages/embedded/integrations/components/IntegrationDialog', () => ({
    default: () => <div data-testid="integration-dialog" />,
}));

vi.mock('@/ee/pages/embedded/integrations/components/IntegrationPublishDialog', () => ({
    default: () => <div data-testid="integration-publish-dialog" />,
}));

vi.mock(
    '@/ee/pages/embedded/integration-instance-configurations/components/integration-instance-configuration-dialog/IntegrationInstanceConfigurationDialog',
    () => ({
        default: ({
            integrationInstanceConfiguration,
            onSuccess,
            triggerNode,
        }: {
            integrationInstanceConfiguration: IntegrationInstanceConfiguration;
            onSuccess?: (id: number) => void;
            triggerNode: React.ReactNode;
        }) => {
            if (!triggerNode) {
                hoisted.configurationDialogOnSuccess.current = onSuccess;
            }

            return (
                <>
                    {triggerNode}

                    <span>{`Configuration dialog for integration ${integrationInstanceConfiguration.integrationId} in environment ${integrationInstanceConfiguration.environmentId}`}</span>
                </>
            );
        },
    })
);

const integration = {
    developmentConfigurationCount: 3,
    id: 1,
    integrationWorkflowIds: [10, 11],
    lastIntegrationVersion: 2,
    lastPublishedDate: new Date(),
    name: 'Mailchimp',
} as Integration;

const renderItem = (overrides: Partial<Integration> = {}, activeTab?: IntegrationListItemTabType) =>
    render(
        <TooltipProvider>
            <Collapsible open={!!activeTab}>
                <IntegrationListItem
                    activeTab={activeTab}
                    configurationsContent={<div>Configurations content</div>}
                    integration={{...integration, ...overrides}}
                    onTabChange={hoisted.onTabChange}
                    workflowsContent={<div>Workflows content</div>}
                />
            </Collapsible>
        </TooltipProvider>
    );

const clickLastMenuTrigger = async () => {
    const menuTrigger = screen
        .getAllByRole('button')
        .filter((button) => button.getAttribute('aria-haspopup') === 'menu')
        .pop();

    await userEvent.click(menuTrigger!);
};

const openMenu = async (triggerName?: string) => {
    renderItem({}, triggerName ? 'workflows' : undefined);

    const menuTriggers = screen
        .getAllByRole('button')
        .filter((button) => button.getAttribute('aria-haspopup') === 'menu');

    const menuTrigger = triggerName
        ? menuTriggers.find((button) => button.getAttribute('aria-label') === triggerName)
        : menuTriggers[menuTriggers.length - 1];

    await userEvent.click(menuTrigger!);
};

describe('IntegrationListItem', () => {
    beforeEach(() => {
        windowResizeObserver();
    });

    afterEach(() => {
        resetAll();
        vi.clearAllMocks();

        hoisted.configurationDialogOnSuccess.current = undefined;
        hoisted.deniedScopes.clear();
    });

    describe('actions menu', () => {
        it('should render with the design-system DropdownMenu', async () => {
            await openMenu();

            expect(screen.getByRole('menu')).toHaveClass('bg-surface-neutral-primary');
            expect(screen.getByRole('menuitem', {name: 'Edit'})).toBeInTheDocument();
            expect(screen.getByRole('menuitem', {name: 'Delete'})).toHaveClass('text-content-destructive-primary');
        });

        it('should open the edit dialog when Edit is clicked', async () => {
            await openMenu();

            await userEvent.click(screen.getByRole('menuitem', {name: 'Edit'}));

            expect(screen.getByTestId('integration-dialog')).toBeInTheDocument();
        });

        it('should navigate to the first workflow when View Workflows is clicked', async () => {
            await openMenu();

            await userEvent.click(screen.getByRole('menuitem', {name: 'View Workflows'}));

            expect(hoisted.navigate).toHaveBeenCalledWith('/embedded/integrations/1/integration-workflows/10');
        });

        it('should not render View Workflows for an integration without workflows', async () => {
            renderItem({integrationWorkflowIds: []});

            const menuTrigger = screen
                .getAllByRole('button')
                .filter((button) => button.getAttribute('aria-haspopup') === 'menu')
                .pop();

            await userEvent.click(menuTrigger!);

            expect(screen.queryByRole('menuitem', {name: 'View Workflows'})).not.toBeInTheDocument();
        });

        it('should open the publish dialog when Publish is clicked', async () => {
            await openMenu();

            await userEvent.click(screen.getByRole('menuitem', {name: 'Publish'}));

            expect(screen.getByTestId('integration-publish-dialog')).toBeInTheDocument();
        });

        it('should group the integration, workflow and configuration actions', async () => {
            await openMenu();

            expect(screen.getByRole('group', {name: 'Integration Actions'})).toHaveTextContent('EditPublish');
            expect(screen.getByRole('group', {name: 'Workflow Actions'})).toHaveTextContent(
                'New WorkflowImport WorkflowView Workflows'
            );
            expect(screen.getByRole('group', {name: 'Configuration Actions'})).toHaveTextContent('New Configuration');
        });

        it('should open the workflow dialog when New Workflow is clicked', async () => {
            await openMenu();

            await userEvent.click(screen.getByRole('menuitem', {name: 'New Workflow'}));

            expect(screen.getByTestId('workflow-dialog')).toBeInTheDocument();
        });

        it('should open the file picker when Import Workflow is clicked in the actions menu', async () => {
            await openMenu();

            const fileInput = document.querySelector('input[type="file"]') as HTMLInputElement;
            const clickSpy = vi.spyOn(fileInput, 'click');

            await userEvent.click(screen.getByRole('menuitem', {name: 'Import Workflow'}));

            expect(clickSpy).toHaveBeenCalled();
        });

        it('should open a Development configuration dialog when New Configuration is clicked', async () => {
            await openMenu();

            await userEvent.click(screen.getByRole('menuitem', {name: 'New Configuration'}));

            expect(screen.getByText('Configuration dialog for integration 1 in environment 0')).toBeInTheDocument();
        });

        it('should not offer New Configuration to a member who may not create configurations', async () => {
            hoisted.deniedScopes.add('INTEGRATION_INSTANCE_CONFIGURATION_CREATE');

            await openMenu();

            expect(screen.queryByRole('menuitem', {name: 'New Configuration'})).not.toBeInTheDocument();
            expect(screen.getByRole('menuitem', {name: 'New Workflow'})).toBeInTheDocument();
        });

        it('should disable New Configuration and explain why until the integration is published', async () => {
            renderItem({lastPublishedDate: undefined});

            const menuTrigger = screen
                .getAllByRole('button')
                .filter((button) => button.getAttribute('aria-haspopup') === 'menu')
                .pop();

            await userEvent.click(menuTrigger!);

            const newConfigurationMenuItem = screen.getByRole('menuitem', {name: 'New Configuration'});

            expect(newConfigurationMenuItem).toHaveAttribute('data-disabled');

            await userEvent.hover(newConfigurationMenuItem.parentElement!);

            expect(await screen.findByRole('tooltip')).toHaveTextContent(
                'Publish the integration before configuring it.'
            );
        });

        it('should offer configuring and no publishing for an unpublished integration without workflows', async () => {
            renderItem({integrationWorkflowIds: [], lastPublishedDate: undefined});

            await clickLastMenuTrigger();

            expect(screen.queryByRole('menuitem', {name: 'Publish'})).not.toBeInTheDocument();
            expect(screen.getByRole('menuitem', {name: 'New Configuration'})).not.toHaveAttribute('data-disabled');
        });

        it('should hide Publish for a published integration whose draft and published version are empty', async () => {
            renderItem({integrationWorkflowIds: [], unpublishedChanges: false});

            await clickLastMenuTrigger();

            expect(screen.queryByRole('menuitem', {name: 'Publish'})).not.toBeInTheDocument();
        });

        it('should enable Publish once every workflow is removed from a published integration', async () => {
            renderItem({integrationWorkflowIds: [], unpublishedChanges: true});

            await clickLastMenuTrigger();

            expect(screen.getByRole('menuitem', {name: 'Publish'})).not.toHaveAttribute('data-disabled');
        });

        it('should switch to the Configurations tab once New Configuration creates a configuration', async () => {
            await openMenu();

            await userEvent.click(screen.getByRole('menuitem', {name: 'New Configuration'}));

            expect(hoisted.onTabChange).not.toHaveBeenCalled();

            act(() => hoisted.configurationDialogOnSuccess.current?.(42));

            expect(hoisted.onTabChange).toHaveBeenCalledWith('configurations');
        });

        it('should ask for confirmation when Delete is clicked', async () => {
            await openMenu();

            await userEvent.click(screen.getByRole('menuitem', {name: 'Delete'}));

            expect(screen.getByText(/permanently delete the integration/)).toBeInTheDocument();
        });
    });

    describe('workflow creation menu', () => {
        it('should render an Import Workflow row', async () => {
            await openMenu('More Workflow Creation Actions');

            expect(screen.getByRole('menu')).toHaveClass('bg-surface-neutral-primary');
            expect(screen.getByRole('menuitem', {name: 'Import Workflow'})).toHaveClass('text-content-neutral-primary');
        });

        it('should open the file picker when Import Workflow is clicked', async () => {
            await openMenu('More Workflow Creation Actions');

            const fileInput = document.querySelector('input[type="file"]') as HTMLInputElement;
            const clickSpy = vi.spyOn(fileInput, 'click');

            await userEvent.click(screen.getByRole('menuitem', {name: 'Import Workflow'}));

            expect(clickSpy).toHaveBeenCalled();
        });
    });

    describe('row click', () => {
        it('should open the workflows tab when a collapsed row is clicked', async () => {
            renderItem();

            await userEvent.click(screen.getByText('V1'));

            expect(hoisted.onTabChange).toHaveBeenCalledWith('workflows');
        });

        it('should not offer to expand an integration whose workflows were all removed and that has no configurations', async () => {
            renderItem({developmentConfigurationCount: 0, integrationWorkflowIds: [], unpublishedChanges: true});

            expect(screen.queryByRole('button', {name: 'Toggle integration'})).not.toBeInTheDocument();

            await userEvent.click(screen.getByText('Mailchimp'));

            expect(hoisted.onTabChange).not.toHaveBeenCalled();
        });

        it('should offer to expand a connection-only integration, which lists its actions', () => {
            renderItem({integrationWorkflowIds: [], lastPublishedDate: undefined});

            expect(screen.getByRole('button', {name: 'Toggle integration'})).toBeInTheDocument();
        });

        it('should open the actions tab when a collapsed connection-only row is clicked', async () => {
            renderItem({integrationWorkflowIds: [], lastPublishedDate: undefined});

            await userEvent.click(screen.getByText('No publishing needed'));

            expect(hoisted.onTabChange).toHaveBeenCalledWith('actions');
        });

        it('should collapse an open row when it is clicked', async () => {
            renderItem({}, 'workflows');

            fireEvent.click(screen.getByText('V1'));

            expect(hoisted.onTabChange).toHaveBeenCalledWith(undefined);
        });

        it('should link the title to the integration with its first workflow without toggling the row', async () => {
            renderItem();

            const titleLink = screen.getByLabelText('Integration title link');

            expect(titleLink).toHaveAttribute('href', '/embedded/integrations/1/integration-workflows/10?');

            await userEvent.click(screen.getByText('Mailchimp'));

            expect(hoisted.onTabChange).not.toHaveBeenCalled();
        });

        it('should show a plain title for an integration without workflows', () => {
            renderItem({integrationWorkflowIds: []});

            expect(screen.queryByLabelText('Integration title link')).not.toBeInTheDocument();
        });

        it('should keep the row as it is when a menu row is clicked', async () => {
            await openMenu();

            await userEvent.click(screen.getByRole('menuitem', {name: 'Publish'}));

            expect(hoisted.onTabChange).not.toHaveBeenCalled();
        });

        it('should keep the row as it is when the menu itself is clicked', async () => {
            await openMenu();

            await userEvent.click(screen.getByRole('menu'));

            expect(hoisted.onTabChange).not.toHaveBeenCalled();
        });
    });

    describe('tabs', () => {
        it('summarizes workflows and configurations and hides the tabs while collapsed', () => {
            renderItem();

            expect(screen.getByText('2 workflows')).toBeInTheDocument();
            expect(screen.getByText('3 configurations')).toBeInTheDocument();
            expect(screen.queryByRole('tab')).not.toBeInTheDocument();
            expect(screen.queryByLabelText('Create Workflow')).not.toBeInTheDocument();
        });

        it("marks the integration name with its component's icon", () => {
            const {container} = renderItem({icon: '<svg data-testid="mailchimp-icon"></svg>'});

            expect(container.querySelector('svg.lucide-component')).not.toBeInTheDocument();
        });

        it('falls back to the component icon when the integration has no icon', () => {
            const {container} = renderItem();

            expect(container.querySelector('svg.lucide-component')).toBeInTheDocument();
        });

        it('shows configurations without a number when the server did not send a count', () => {
            renderItem({developmentConfigurationCount: undefined});

            expect(screen.getByText('configurations')).toBeInTheDocument();
            expect(screen.queryByText('0 configurations')).not.toBeInTheDocument();
        });

        it('shows one configuration in the singular', () => {
            renderItem({developmentConfigurationCount: 1});

            expect(screen.getByText('1 configuration')).toBeInTheDocument();
        });

        it('shows the tabs and the active tab content when expanded', () => {
            renderItem({}, 'configurations');

            expect(screen.getByRole('tab', {name: 'Configurations'})).toHaveAttribute('aria-selected', 'true');
            expect(screen.getByText('Configurations content')).toBeInTheDocument();
        });

        it('switches tabs', async () => {
            renderItem({}, 'workflows');

            await userEvent.click(screen.getByRole('tab', {name: 'Configurations'}));

            expect(hoisted.onTabChange).toHaveBeenCalledWith('configurations');
        });

        it('offers New Workflow on the workflows tab', () => {
            renderItem({}, 'workflows');

            expect(screen.getByLabelText('Create Workflow')).toHaveTextContent('New Workflow');
            expect(screen.queryByLabelText('Create Configuration')).not.toBeInTheDocument();
        });

        it('offers a Development New Configuration for the integration on the configurations tab', () => {
            renderItem({}, 'configurations');

            expect(screen.getByLabelText('Create Configuration')).toBeEnabled();
            expect(screen.getByLabelText('Create Configuration')).toHaveTextContent('New Configuration');
            expect(screen.getByText('Configuration dialog for integration 1 in environment 0')).toBeInTheDocument();
            expect(screen.queryByLabelText('Create Workflow')).not.toBeInTheDocument();
        });

        it('hides New Configuration on the configurations tab from a member who may not create configurations', () => {
            hoisted.deniedScopes.add('INTEGRATION_INSTANCE_CONFIGURATION_CREATE');

            renderItem({}, 'configurations');

            expect(screen.queryByLabelText('Create Configuration')).not.toBeInTheDocument();
        });

        it('hides New Workflow while the integration has no workflows', () => {
            renderItem({integrationWorkflowIds: []}, 'workflows');

            expect(screen.queryByLabelText('Create Workflow')).not.toBeInTheDocument();
        });

        it('hides New Configuration while the integration has no configurations', () => {
            renderItem({developmentConfigurationCount: 0}, 'configurations');

            expect(screen.queryByLabelText('Create Configuration')).not.toBeInTheDocument();
        });

        it('hides New Configuration until the integration is published', () => {
            renderItem({lastPublishedDate: undefined}, 'configurations');

            expect(screen.queryByLabelText('Create Configuration')).not.toBeInTheDocument();
            expect(screen.queryByText(/Configuration dialog/)).not.toBeInTheDocument();
        });
    });

    describe('status badge', () => {
        it('should show the published version when the draft matches it', () => {
            renderItem({lastIntegrationVersion: 3, lastStatus: IntegrationStatus.Draft, unpublishedChanges: false});

            expect(screen.getByText('PUBLISHED').parentElement).toHaveTextContent('V2PUBLISHED');
        });

        it('should show the draft version when the draft has unpublished changes', () => {
            renderItem({lastIntegrationVersion: 3, lastStatus: IntegrationStatus.Draft, unpublishedChanges: true});

            expect(screen.getByText('DRAFT').parentElement).toHaveTextContent('V3DRAFT');
            expect(screen.queryByText('PUBLISHED')).not.toBeInTheDocument();
        });

        it('should replace the version with a No workflows badge for a connection-only integration', () => {
            renderItem({integrationWorkflowIds: [], lastIntegrationVersion: 2, unpublishedChanges: false});

            expect(screen.getByText('No workflows')).toBeInTheDocument();
            expect(screen.queryByText('PUBLISHED')).not.toBeInTheDocument();
            expect(screen.queryByText(/^Published at/)).not.toBeInTheDocument();
        });

        it('should keep the version while the removal of all workflows is unpublished', () => {
            renderItem({
                integrationWorkflowIds: [],
                lastIntegrationVersion: 2,
                lastStatus: IntegrationStatus.Draft,
                unpublishedChanges: true,
            });

            expect(screen.getByText('DRAFT').parentElement).toHaveTextContent('V2DRAFT');
            expect(screen.queryByText('No workflows')).not.toBeInTheDocument();
        });
    });
});
