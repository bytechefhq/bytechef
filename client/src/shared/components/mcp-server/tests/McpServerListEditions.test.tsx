import EmbeddedMcpServerList from '@/ee/pages/embedded/mcp-servers/components/mcp-server-list/McpServerList';
import AutomationMcpServerList from '@/pages/automation/mcp-servers/components/mcp-server-list/McpServerList';
import {McpServer} from '@/shared/middleware/graphql';
import {render, resetAll, screen, userEvent, windowResizeObserver} from '@/shared/util/test-utils';
import {ComponentType} from 'react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

interface McpServerListPropsI {
    mcpServers: McpServer[];
}

const hoisted = vi.hoisted(() => ({
    createDialogMock:
        (label: string) =>
        ({mcpServer, mcpServerId}: {mcpServer?: {name: string}; mcpServerId?: string}) => (
            <div role="dialog">{`${label} for ${mcpServerId ?? mcpServer?.name}`}</div>
        ),
    renderServerName: ({mcpServer, onSelect}: {mcpServer: {name: string}; onSelect: () => void}) => (
        <button onClick={onSelect} type="button">
            {mcpServer.name}
        </button>
    ),
    useMcpServerList: (mcpServers: unknown[]) => ({createHandleRefresh: () => () => {}, sortedMcpServers: mcpServers}),
}));

vi.mock('@/shared/hooks/useHasEmbeddedScope', () => ({
    useHasEmbeddedScope: () => true,
}));

vi.mock('@/shared/hooks/useHasWorkspaceScope', () => ({
    useHasWorkspaceScope: () => true,
}));

vi.mock('@/shared/middleware/graphql', () => ({
    useMcpAutomationProjectConfigurationsByServerIdQuery: () => ({data: undefined}),
    useMcpIntegrationInstanceConfigurationsByServerIdQuery: () => ({data: undefined}),
    useMcpProjectsByServerIdQuery: () => ({data: undefined}),
    useMcpServerCatalogQuery: () => ({data: undefined}),
}));

vi.mock('@/shared/components/mcp-server/connect/McpConnectPanel', () => ({
    default: () => <div>Server configuration</div>,
}));

vi.mock('@/shared/components/mcp-server/McpServerConfigurationCode', () => ({
    default: () => <div>Server configuration</div>,
}));

vi.mock('@/pages/automation/mcp-servers/components/mcp-component-dialog/McpComponentDialog', () => ({
    default: hoisted.createDialogMock('Project component dialog'),
}));

vi.mock('@/pages/automation/mcp-servers/components/McpProjectWorkflowDialog', () => ({
    default: hoisted.createDialogMock('Project workflow dialog'),
}));

vi.mock('@/ee/pages/embedded/mcp-servers/components/mcp-component-dialog/McpComponentDialog', () => ({
    default: hoisted.createDialogMock('Integration component dialog'),
}));

vi.mock('@/ee/pages/embedded/mcp-servers/components/McpIntegrationInstanceConfigurationWorkflowDialog', () => ({
    default: hoisted.createDialogMock('Integration workflow dialog'),
}));

vi.mock('@/pages/automation/mcp-servers/components/mcp-server-list/McpServerListItem', () => ({
    default: hoisted.renderServerName,
}));

vi.mock('@/ee/pages/embedded/mcp-servers/components/mcp-server-list/McpServerListItem', () => ({
    default: hoisted.renderServerName,
}));

vi.mock('@/pages/automation/mcp-servers/components/mcp-server-list/McpServerToolsContent', () => ({
    default: ({onAddWorkflowsClick}: {onAddWorkflowsClick: () => void}) => (
        <button onClick={onAddWorkflowsClick} type="button">
            Section Add Workflows
        </button>
    ),
}));

vi.mock('@/ee/pages/embedded/mcp-servers/components/mcp-server-list/McpServerToolsContent', () => ({
    default: ({onAddWorkflowsClick}: {onAddWorkflowsClick: () => void}) => (
        <button onClick={onAddWorkflowsClick} type="button">
            Section Add Workflows
        </button>
    ),
}));

vi.mock('@/pages/automation/mcp-servers/components/mcp-server-list/hooks/useMcpServerList', () => ({
    default: hoisted.useMcpServerList,
}));

vi.mock('@/ee/pages/embedded/mcp-servers/components/mcp-server-list/hooks/useMcpServerList', () => ({
    default: hoisted.useMcpServerList,
}));

const mcpServers = [{id: '1', name: 'mcpserver1', url: 'http://127.0.0.1/api/embedded/abc/mcp'} as McpServer];

const editions: {
    componentDialogLabel: string;
    edition: string;
    mcpServerList: ComponentType<McpServerListPropsI>;
    tabBarAddWorkflowsButton: boolean;
    workflowDialogLabel: string;
}[] = [
    {
        componentDialogLabel: 'Project component dialog for 1',
        edition: 'automation',
        mcpServerList: AutomationMcpServerList,
        tabBarAddWorkflowsButton: true,
        workflowDialogLabel: 'Project workflow dialog for mcpserver1',
    },
    {
        componentDialogLabel: 'Integration component dialog for 1',
        edition: 'embedded',
        mcpServerList: EmbeddedMcpServerList,
        tabBarAddWorkflowsButton: false,
        workflowDialogLabel: 'Integration workflow dialog for mcpserver1',
    },
];

beforeEach(() => {
    windowResizeObserver();
});

afterEach(() => {
    resetAll();
    vi.clearAllMocks();
});

describe.each(editions)(
    '$edition McpServerList',
    ({componentDialogLabel, mcpServerList: McpServerList, tabBarAddWorkflowsButton, workflowDialogLabel}) => {
        it('shows the server tabs only after the server row opens its details sheet', async () => {
            render(<McpServerList mcpServers={mcpServers} />);

            expect(screen.queryByRole('tab', {name: 'Connect'})).not.toBeInTheDocument();

            await userEvent.click(screen.getByRole('button', {name: 'mcpserver1'}));

            expect(screen.getByRole('tab', {name: 'Connect'})).toBeInTheDocument();
        });

        it('opens its own component dialog from the Tools tab Add Component button', async () => {
            render(<McpServerList mcpServers={mcpServers} />);

            await userEvent.click(screen.getByRole('button', {name: 'mcpserver1'}));

            await userEvent.click(screen.getByRole('button', {name: 'Add Component'}));

            expect(screen.getByText(componentDialogLabel)).toBeInTheDocument();
        });

        it('opens its own workflow dialog from the Workflow Tools tab', async () => {
            render(<McpServerList mcpServers={mcpServers} />);

            await userEvent.click(screen.getByRole('button', {name: 'mcpserver1'}));

            await userEvent.click(screen.getByRole('tab', {name: /^Workflow Tools/}));

            if (tabBarAddWorkflowsButton) {
                await userEvent.click(screen.getByRole('button', {name: 'Add Workflows'}));
            } else {
                expect(screen.queryByRole('button', {name: 'Add Workflows'})).not.toBeInTheDocument();

                await userEvent.click(screen.getByRole('button', {name: 'Section Add Workflows'}));
            }

            expect(screen.getByText(workflowDialogLabel)).toBeInTheDocument();
        });

        it('shows the server configuration on the Connect tab', async () => {
            render(<McpServerList mcpServers={mcpServers} />);

            await userEvent.click(screen.getByRole('button', {name: 'mcpserver1'}));

            await userEvent.click(screen.getByRole('tab', {name: 'Connect'}));

            expect(screen.getByText('Server configuration')).toBeInTheDocument();
            expect(screen.queryByRole('button', {name: 'Add Component'})).not.toBeInTheDocument();
        });
    }
);
