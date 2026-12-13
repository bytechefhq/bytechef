import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import {MODE, Source, useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import {McpServer} from '@/shared/middleware/graphql';
import {render, resetAll, screen, userEvent, windowResizeObserver} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import EmbeddedMcpServerSheet from '../EmbeddedMcpServerSheet';

const hoisted = vi.hoisted(() => ({
    invalidateQueries: vi.fn(),
}));

vi.mock('@tanstack/react-query', async () => {
    const actual = await vi.importActual<typeof import('@tanstack/react-query')>('@tanstack/react-query');

    return {
        ...actual,
        useQueryClient: () => ({invalidateQueries: hoisted.invalidateQueries}),
    };
});

vi.mock('@/shared/stores/useApplicationInfoStore', () => ({
    useApplicationInfoStore: (selector: (state: Record<string, unknown>) => unknown) =>
        selector({ai: {copilot: {enabled: true}}}),
}));

vi.mock('@/shared/components/copilot/CopilotPanel', () => ({
    default: ({open}: {open: boolean}) => (open ? <div>Copilot panel</div> : null),
}));

vi.mock('@/components/Tooltip/Tooltip', () => ({
    Tooltip: ({children}: {children: React.ReactNode}) => <>{children}</>,
    TooltipContent: ({children}: {children: React.ReactNode}) => <div>{children}</div>,
    TooltipTrigger: ({children}: {children: React.ReactNode}) => <>{children}</>,
}));

vi.mock('@/shared/components/mcp-server/McpServerTabs', () => ({
    default: ({mcpServer}: {mcpServer: McpServer}) => <div>{`Tabs for ${mcpServer.name}`}</div>,
}));

const mcpServer = {id: '9', name: 'Customer Server'} as McpServer;

const renderSheet = () =>
    render(
        <EmbeddedMcpServerSheet
            connectContent={<div>Connect content</div>}
            mcpComponentDialog={() => null}
            mcpServer={mcpServer}
            onOpenChange={vi.fn()}
            open
            toolsContent={() => null}
            workflowDialog={() => null}
        />
    );

beforeEach(() => {
    windowResizeObserver();
});

afterEach(() => {
    resetAll();
    vi.clearAllMocks();
});

describe('EmbeddedMcpServerSheet', () => {
    it('opens the Embedded MCP server Copilot in build mode for the open server', async () => {
        renderSheet();

        await userEvent.click(screen.getByRole('button', {name: 'Open Copilot panel'}));

        expect(screen.getByText('Copilot panel')).toBeInTheDocument();
        expect(useCopilotStore.getState().context).toEqual({
            mode: MODE.BUILD,
            parameters: {mcpServerId: '9'},
            source: Source.MCP_SERVER_EMBEDDED,
        });
    });

    it('refreshes the server and its tools after an Embedded MCP server Copilot turn', () => {
        renderSheet();

        useCopilotPostTurnRegistry.getState().runFor(Source.MCP_SERVER_EMBEDDED);

        expect(hoisted.invalidateQueries).toHaveBeenCalledWith({queryKey: ['embeddedMcpServers']});
        expect(hoisted.invalidateQueries).toHaveBeenCalledWith({queryKey: ['embeddedMcpComponentsByServerId']});
        expect(hoisted.invalidateQueries).toHaveBeenCalledWith({
            queryKey: ['mcpIntegrationInstanceConfigurationsByServerId'],
        });
    });

    it('leaves the workspace MCP server Copilot turns alone', () => {
        renderSheet();

        useCopilotPostTurnRegistry.getState().runFor(Source.MCP_SERVER);

        expect(hoisted.invalidateQueries).not.toHaveBeenCalled();
    });
});
