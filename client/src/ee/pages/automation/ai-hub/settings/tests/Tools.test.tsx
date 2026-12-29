import {
    ComponentsTabToolbarProvider,
    ComponentsTabToolbarSlot,
} from '@/ee/pages/settings/platform/components/components/ComponentsTabToolbar';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {render, screen, userEvent, within} from '@/shared/util/test-utils';
import {beforeEach, expect, it, vi} from 'vitest';

import Tools from '../Tools';

const renderTools = () =>
    render(
        <ComponentsTabToolbarProvider>
            <ComponentsTabToolbarSlot />

            <Tools />
        </ComponentsTabToolbarProvider>
    );

const hoisted = vi.hoisted(() => ({
    addMcpServerAllowed: true,
    connections: [] as {componentName: string; id?: number; name?: string}[],
    disabledTools: [] as {componentName: string; id: string; toolName?: string | null}[],
    mutate: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useAiHubDisabledToolsQuery: () => ({data: {aiHubDisabledTools: hoisted.disabledTools}, isLoading: false}),
    useUpdateAiHubToolEnabledMutation: () => ({mutate: hoisted.mutate}),
}));

vi.mock('@/ee/pages/automation/ai-hub/hooks/useAddMcpServerAllowed', () => ({
    useAddMcpServerAllowed: () => hoisted.addMcpServerAllowed,
}));

vi.mock('@/ee/pages/automation/ai-hub/components/AddMcpServerDialog', () => ({
    default: () => <div role="dialog">Add MCP server dialog</div>,
}));

vi.mock('@/shared/queries/automation/connections.queries', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/queries/automation/connections.queries')>()),
    useGetWorkspaceConnectionsQuery: () => ({data: hoisted.connections, isLoading: false}),
}));

vi.mock('@/shared/queries/automation/componentDefinitions.queries', () => ({
    useGetComponentDefinitionsQuery: () => ({
        data: [
            {clusterElementsCount: {TOOLS: 2}, name: 'slack', title: 'Slack', version: 1},
            {clusterElementsCount: {TOOLS: 1}, name: 'gmail', title: 'Gmail', version: 1},
            {clusterElementsCount: {TOOLS: 1}, name: 'jira', title: 'Jira', version: 1},
            {clusterElementsCount: {TOOLS: 1}, name: 'mcpClient', title: 'MCP Client', version: 1},
            {clusterElementsCount: {}, name: 'postgresql', title: 'PostgreSQL', version: 1},
        ],
        isLoading: false,
    }),
}));

vi.mock('@/shared/queries/platform/componentDefinitions.queries', () => ({
    useGetComponentDefinitionQuery: ({componentName}: {componentName: string}, enabled: boolean) => ({
        data:
            enabled && componentName === 'slack'
                ? {
                      clusterElements: [
                          {name: 'sendMessage', title: 'Send Message', type: 'TOOLS'},
                          {name: 'listChannels', title: 'List Channels', type: 'TOOLS'},
                          {name: 'approvalChannel', title: 'Approval Channel', type: 'APPROVAL_CHANNELS'},
                      ],
                  }
                : undefined,
        isLoading: false,
    }),
}));

vi.mock('@/pages/automation/connections2/components/LazyConnectionDialog', () => ({
    default: ({componentDefinitions}: {componentDefinitions: {name: string}[]}) => (
        <div role="dialog">{componentDefinitions.map(({name}) => name).join(',')}</div>
    ),
}));

beforeEach(() => {
    vi.clearAllMocks();

    hoisted.connections = [{componentName: 'slack'}, {componentName: 'gmail'}, {componentName: 'postgresql'}];
    hoisted.addMcpServerAllowed = true;
    hoisted.disabledTools = [];

    useWorkspaceStore.setState({currentWorkspaceId: 7});
});

it('lists the connected components that have tools, all on', () => {
    renderTools();

    expect(screen.getAllByRole('switch').map((toolSwitch) => toolSwitch.getAttribute('aria-label'))).toEqual([
        'Use Gmail',
        'Use Slack',
    ]);
    expect(screen.getByRole('switch', {name: 'Use Slack'})).toBeChecked();
});

it('turns a component off and a single tool off', async () => {
    const user = userEvent.setup();

    renderTools();

    await user.click(screen.getByRole('switch', {name: 'Use Slack'}));

    expect(hoisted.mutate).toHaveBeenLastCalledWith({
        componentName: 'slack',
        enabled: false,
        toolName: undefined,
        workspaceId: '7',
    });

    await user.click(screen.getByRole('button', {name: 'Slack'}));

    const tools = within(screen.getByRole('list', {name: 'Slack tools'}));

    expect(tools.getAllByRole('switch')).toHaveLength(2);

    await user.click(tools.getByRole('switch', {name: 'Use Slack Send Message'}));

    expect(hoisted.mutate).toHaveBeenLastCalledWith({
        componentName: 'slack',
        enabled: false,
        toolName: 'sendMessage',
        workspaceId: '7',
    });
});

it('shows how many tools of a component are off', async () => {
    hoisted.disabledTools = [{componentName: 'slack', id: '1', toolName: 'sendMessage'}];

    const user = userEvent.setup();

    renderTools();

    expect(screen.getByText('1 off')).toBeInTheDocument();

    await user.click(screen.getByRole('button', {name: /Slack/}));

    expect(screen.getByRole('switch', {name: 'Use Slack Send Message'})).not.toBeChecked();
    expect(screen.getByRole('switch', {name: 'Use Slack List Channels'})).toBeChecked();
});

it('turns every tool of a switched off component off and locks it', async () => {
    hoisted.disabledTools = [{componentName: 'slack', id: '1', toolName: null}];

    const user = userEvent.setup();

    renderTools();

    expect(screen.getByRole('switch', {name: 'Use Slack'})).not.toBeChecked();

    await user.click(screen.getByRole('button', {name: 'Slack'}));

    const sendMessageSwitch = screen.getByRole('switch', {name: 'Use Slack Send Message'});

    expect(sendMessageSwitch).not.toBeChecked();
    expect(sendMessageSwitch).toBeDisabled();
});

it('offers only components with tools in the connection dialog', async () => {
    hoisted.connections = [];

    const user = userEvent.setup();

    renderTools();

    expect(screen.getByRole('heading', {name: 'No tools yet'})).toBeInTheDocument();

    await user.click(screen.getByRole('button', {name: 'Add connection'}));

    expect(await screen.findByRole('dialog')).toHaveTextContent('gmail,jira,slack');
});

it('lists every MCP server with its own switch instead of the MCP client', async () => {
    hoisted.connections = [
        {componentName: 'mcpClient', id: 11, name: 'My GitHub'},
        {componentName: 'mcpClient', id: 12, name: 'My Linear'},
    ];
    hoisted.disabledTools = [{componentName: 'mcpClient', id: '1', toolName: '12'}];

    const user = userEvent.setup();

    renderTools();

    expect(screen.queryByRole('switch', {name: 'Use MCP Client'})).not.toBeInTheDocument();
    expect(screen.getByRole('switch', {name: 'Use My GitHub'})).toBeChecked();
    expect(screen.getByRole('switch', {name: 'Use My Linear'})).not.toBeChecked();

    await user.click(screen.getByRole('switch', {name: 'Use My GitHub'}));

    expect(hoisted.mutate).toHaveBeenCalledWith({
        componentName: 'mcpClient',
        enabled: false,
        toolName: '11',
        workspaceId: '7',
    });
});

it('opens the Add MCP server dialog', async () => {
    const user = userEvent.setup();

    renderTools();

    await user.click(screen.getByRole('button', {name: 'Add MCP server'}));

    expect(await screen.findByRole('dialog')).toHaveTextContent('Add MCP server dialog');
});

it('hides Add MCP server from users who cannot create connections', () => {
    hoisted.addMcpServerAllowed = false;

    renderTools();

    expect(screen.queryByRole('button', {name: 'Add MCP server'})).not.toBeInTheDocument();
});

it('turns the MCP servers back on only through the switch for all of them', async () => {
    hoisted.connections = [{componentName: 'mcpClient', id: 11, name: 'My GitHub'}];
    hoisted.disabledTools = [{componentName: 'mcpClient', id: '1', toolName: null}];

    const user = userEvent.setup();

    renderTools();

    expect(screen.getByRole('switch', {name: 'Use My GitHub'})).toBeDisabled();

    await user.click(screen.getByRole('switch', {name: 'Use all MCP servers'}));

    expect(hoisted.mutate).toHaveBeenCalledTimes(1);
    expect(hoisted.mutate).toHaveBeenCalledWith({
        componentName: 'mcpClient',
        enabled: true,
        toolName: undefined,
        workspaceId: '7',
    });
});
