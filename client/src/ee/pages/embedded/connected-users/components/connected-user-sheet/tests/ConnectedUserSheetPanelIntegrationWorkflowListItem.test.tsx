import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import ConnectedUserSheetPanelIntegrationWorkflowListItem from '@/ee/pages/embedded/connected-users/components/connected-user-sheet/ConnectedUserSheetPanelIntegrationWorkflowListItem';
import useIntegrationInstanceConfigurationWorkflowSheetStore from '@/ee/pages/embedded/integration-instance-configurations/stores/useIntegrationInstanceConfigurationWorkflowSheetStore';
import {
    IntegrationInstance,
    IntegrationInstanceConfiguration,
    IntegrationInstanceConfigurationWorkflow,
    IntegrationInstanceWorkflow,
    Workflow,
} from '@/ee/shared/middleware/embedded/configuration';
import {render, resetAll, screen, userEvent, windowResizeObserver} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

const hoisted = vi.hoisted(() => ({
    copyToClipboard: vi.fn(),
}));

vi.mock('@uidotdev/usehooks', () => ({
    useCopyToClipboard: () => [null, hoisted.copyToClipboard],
}));

vi.mock('@/shared/hooks/useHasEmbeddedScope', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/hooks/useHasEmbeddedScope')>()),
    useHasEmbeddedScope: () => true,
}));

vi.mock('@/shared/util/clipboard-utils', () => ({
    copyTextToClipboard: (value: string) => {
        hoisted.copyToClipboard(value);

        return Promise.resolve(true);
    },
}));

vi.mock('@/ee/shared/mutations/embedded/integrationInstanceWorkflows.mutations', () => ({
    useEnableIntegrationInstanceWorkflowMutation: () => ({isPending: false, mutate: vi.fn()}),
}));

vi.mock(
    '@/ee/pages/embedded/connected-users/components/connected-user-sheet/ConnectedUserIntegrationWorkflowEditDialog',
    () => ({
        default: ({provisioned}: {provisioned?: boolean}) => (
            <div role="dialog">{provisioned ? 'provisioned edit dialog' : 'self-created edit dialog'}</div>
        ),
    })
);

vi.mock('@/shared/hooks/useWorkflowComponentDefinitions', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/hooks/useWorkflowComponentDefinitions')>()),
    default: () => ({workflowComponentDefinitions: {}, workflowTaskDispatcherDefinitions: {}}),
}));

const integrationInstance = {
    connectedUserId: 7,
    id: 3,
    integrationInstanceWorkflows: [],
} as unknown as IntegrationInstance;

const integrationInstanceConfiguration = {
    id: 11,
    integrationVersion: 5,
    name: 'Gmail Code',
} as unknown as IntegrationInstanceConfiguration;

const integrationInstanceConfigurationWorkflow = {
    enabled: true,
    workflowId: 'workflow-1',
} as unknown as IntegrationInstanceConfigurationWorkflow;

const workflow = {
    id: 'workflow-1',
    label: 'Notify Slack on New Email',
} as unknown as Workflow;

describe('ConnectedUserSheetPanelIntegrationWorkflowListItem', () => {
    beforeEach(() => {
        windowResizeObserver();

        useIntegrationInstanceConfigurationWorkflowSheetStore.setState({
            connectedUserId: undefined,
            integrationInstanceConfigurationId: undefined,
            integrationInstanceConfigurationWorkflowSheetOpen: false,
            workflow: undefined,
        });
    });

    afterEach(() => {
        resetAll();
        vi.clearAllMocks();
    });

    it("should open the workflow's executions for the connected user when the workflow is clicked", async () => {
        render(
            <TooltipProvider>
                <ul>
                    <ConnectedUserSheetPanelIntegrationWorkflowListItem
                        integrationInstance={integrationInstance}
                        integrationInstanceConfiguration={integrationInstanceConfiguration}
                        integrationInstanceConfigurationWorkflow={integrationInstanceConfigurationWorkflow}
                        workflow={workflow}
                    />
                </ul>
            </TooltipProvider>
        );

        await userEvent.click(screen.getByRole('button', {name: 'Notify Slack on New Email'}));

        const state = useIntegrationInstanceConfigurationWorkflowSheetStore.getState();

        expect(state.integrationInstanceConfigurationWorkflowSheetOpen).toBe(true);
        expect(state.connectedUserId).toBe(7);
        expect(state.integrationInstanceConfigurationId).toBe(11);
        expect(state.integrationInstanceConfigurationName).toBe('Gmail Code');
        expect(state.integrationVersion).toBe(5);
        expect(state.workflow).toBe(workflow);
    });

    it("should open the workflow's executions when the row is clicked outside the workflow name", async () => {
        render(
            <TooltipProvider>
                <ul>
                    <ConnectedUserSheetPanelIntegrationWorkflowListItem
                        integrationInstance={integrationInstance}
                        integrationInstanceConfiguration={integrationInstanceConfiguration}
                        integrationInstanceConfigurationWorkflow={integrationInstanceConfigurationWorkflow}
                        workflow={workflow}
                    />
                </ul>
            </TooltipProvider>
        );

        await userEvent.click(screen.getByRole('listitem').firstElementChild as HTMLElement);

        expect(
            useIntegrationInstanceConfigurationWorkflowSheetStore.getState()
                .integrationInstanceConfigurationWorkflowSheetOpen
        ).toBe(true);
    });

    it('shows when the workflow last ran for this integration instance', () => {
        const lastExecutionDate = new Date('2026-10-28T12:00:00Z');

        render(
            <TooltipProvider>
                <ul>
                    <ConnectedUserSheetPanelIntegrationWorkflowListItem
                        integrationInstance={integrationInstance}
                        integrationInstanceConfiguration={integrationInstanceConfiguration}
                        integrationInstanceConfigurationWorkflow={integrationInstanceConfigurationWorkflow}
                        integrationInstanceWorkflow={{enabled: true, lastExecutionDate} as IntegrationInstanceWorkflow}
                        workflow={workflow}
                    />
                </ul>
            </TooltipProvider>
        );

        expect(
            screen.getByText(
                `Executed at ${lastExecutionDate.toLocaleDateString()} ${lastExecutionDate.toLocaleTimeString()}`
            )
        ).toBeInTheDocument();
    });

    it('marks a workflow that an MCP server exposes as a tool', () => {
        render(
            <TooltipProvider>
                <ul>
                    <ConnectedUserSheetPanelIntegrationWorkflowListItem
                        integrationInstance={integrationInstance}
                        integrationInstanceConfiguration={integrationInstanceConfiguration}
                        integrationInstanceConfigurationWorkflow={integrationInstanceConfigurationWorkflow}
                        mcpTool
                        workflow={workflow}
                    />
                </ul>
            </TooltipProvider>
        );

        expect(screen.getByText('MCP tool')).toBeInTheDocument();
    });

    it('keeps the switch of a workflow that an MCP server also exposes', () => {
        render(
            <TooltipProvider>
                <ul>
                    <ConnectedUserSheetPanelIntegrationWorkflowListItem
                        integrationInstance={integrationInstance}
                        integrationInstanceConfiguration={integrationInstanceConfiguration}
                        integrationInstanceConfigurationWorkflow={integrationInstanceConfigurationWorkflow}
                        integrationInstanceWorkflow={{enabled: true} as IntegrationInstanceWorkflow}
                        mcpTool
                        workflow={workflow}
                    />
                </ul>
            </TooltipProvider>
        );

        expect(screen.getByRole('switch')).toBeEnabled();
        expect(screen.getByRole('switch')).toBeChecked();
    });

    it('keeps the switch of a workflow that no MCP server exposes', () => {
        render(
            <TooltipProvider>
                <ul>
                    <ConnectedUserSheetPanelIntegrationWorkflowListItem
                        integrationInstance={integrationInstance}
                        integrationInstanceConfiguration={integrationInstanceConfiguration}
                        integrationInstanceConfigurationWorkflow={integrationInstanceConfigurationWorkflow}
                        integrationInstanceWorkflow={{enabled: true} as IntegrationInstanceWorkflow}
                        workflow={workflow}
                    />
                </ul>
            </TooltipProvider>
        );

        expect(screen.getByRole('switch')).toBeEnabled();
    });

    it('shows no executions for a workflow that never ran for this integration instance', () => {
        render(
            <TooltipProvider>
                <ul>
                    <ConnectedUserSheetPanelIntegrationWorkflowListItem
                        integrationInstance={integrationInstance}
                        integrationInstanceConfiguration={integrationInstanceConfiguration}
                        integrationInstanceConfigurationWorkflow={integrationInstanceConfigurationWorkflow}
                        workflow={workflow}
                    />
                </ul>
            </TooltipProvider>
        );

        expect(screen.getByText('No executions')).toBeInTheDocument();
    });

    it('copies the workflow uuid that the request trigger runs the workflow by', async () => {
        render(
            <TooltipProvider>
                <ul>
                    <ConnectedUserSheetPanelIntegrationWorkflowListItem
                        integrationInstance={integrationInstance}
                        integrationInstanceConfiguration={integrationInstanceConfiguration}
                        integrationInstanceConfigurationWorkflow={integrationInstanceConfigurationWorkflow}
                        workflow={{...workflow, workflowUuid: 'workflow-uuid-1'} as Workflow}
                    />
                </ul>
            </TooltipProvider>
        );

        await userEvent.click(screen.getByRole('button', {name: 'More actions'}));
        await userEvent.click(screen.getByRole('menuitem', {name: 'Copy Workflow UUID'}));

        expect(hoisted.copyToClipboard).toHaveBeenCalledWith('workflow-uuid-1');
    });

    const renderWithIntegrationInstanceWorkflow = (integrationInstanceWorkflow: IntegrationInstanceWorkflow) =>
        render(
            <TooltipProvider>
                <ul>
                    <ConnectedUserSheetPanelIntegrationWorkflowListItem
                        integrationInstance={integrationInstance}
                        integrationInstanceConfiguration={integrationInstanceConfiguration}
                        integrationInstanceConfigurationWorkflow={integrationInstanceConfigurationWorkflow}
                        integrationInstanceWorkflow={integrationInstanceWorkflow}
                        workflow={workflow}
                    />
                </ul>
            </TooltipProvider>
        );

    it('copies the static webhook url of a workflow that starts with a webhook trigger', async () => {
        renderWithIntegrationInstanceWorkflow({
            enabled: true,
            staticWebhookUrl: 'https://example.com/webhooks/abc',
        } as IntegrationInstanceWorkflow);

        await userEvent.click(screen.getByRole('button', {name: 'Copy webhook URL'}));

        expect(hoisted.copyToClipboard).toHaveBeenCalledWith('https://example.com/webhooks/abc');
    });

    it('disables copying the static webhook url of a disabled workflow', () => {
        renderWithIntegrationInstanceWorkflow({
            enabled: false,
            staticWebhookUrl: 'https://example.com/webhooks/abc',
        } as IntegrationInstanceWorkflow);

        expect(screen.getByRole('button', {name: 'Copy webhook URL'})).toBeDisabled();
    });

    it('shows no webhook url for a workflow without a static webhook trigger', () => {
        renderWithIntegrationInstanceWorkflow({enabled: true} as IntegrationInstanceWorkflow);

        expect(screen.queryByRole('button', {name: 'Copy webhook URL'})).not.toBeInTheDocument();
    });

    it.each([
        [true, 'provisioned edit dialog'],
        [false, 'self-created edit dialog'],
    ])('tells the edit dialog whether the integration is provisioned (%s)', async (provisioned, dialogText) => {
        render(
            <TooltipProvider>
                <ul>
                    <ConnectedUserSheetPanelIntegrationWorkflowListItem
                        integrationInstance={integrationInstance}
                        integrationInstanceConfiguration={integrationInstanceConfiguration}
                        integrationInstanceConfigurationWorkflow={integrationInstanceConfigurationWorkflow}
                        provisioned={provisioned}
                        workflow={workflow}
                    />
                </ul>
            </TooltipProvider>
        );

        await userEvent.click(screen.getByRole('button', {name: 'More actions'}));
        await userEvent.click(screen.getByRole('menuitem', {name: 'Edit'}));

        expect(screen.getByRole('dialog')).toHaveTextContent(dialogText);
    });
});
