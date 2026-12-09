import {MODE, Source, useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import {McpServer} from '@/shared/middleware/graphql';
import {render, resetAll, screen, userEvent, windowResizeObserver} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import McpServerSheet from '../McpServerSheet';

const hoisted = vi.hoisted(() => ({
    copilotEnabled: true,
}));

vi.mock('@/shared/stores/useApplicationInfoStore', () => ({
    useApplicationInfoStore: (selector: (state: Record<string, unknown>) => unknown) =>
        selector({ai: {copilot: {enabled: hoisted.copilotEnabled}}}),
}));

vi.mock('@/shared/components/copilot/CopilotPanel', () => ({
    default: ({onClose, open}: {onClose: () => void; open: boolean}) =>
        open ? (
            <div>
                <span>Copilot panel</span>

                <button onClick={onClose} type="button">
                    Close Copilot
                </button>
            </div>
        ) : null,
}));

vi.mock('@/components/Tooltip/Tooltip', () => ({
    Tooltip: ({children}: {children: React.ReactNode}) => <>{children}</>,
    TooltipContent: ({children}: {children: React.ReactNode}) => <div>{children}</div>,
    TooltipTrigger: ({children}: {children: React.ReactNode}) => <>{children}</>,
}));

vi.mock('../McpServerTabs', () => ({
    default: ({mcpServer}: {mcpServer: McpServer}) => <div>{`Tabs for ${mcpServer.name}`}</div>,
}));

const mcpServer = {id: '7', name: 'Sales Server'} as McpServer;

const renderSheet = ({
    copilotSource,
    onOpenChange = vi.fn(),
}: {copilotSource?: Source; onOpenChange?: (open: boolean) => void} = {}) =>
    render(
        <McpServerSheet
            connectContent={<div>Connect content</div>}
            copilotSource={copilotSource}
            mcpComponentDialog={() => null}
            mcpServer={mcpServer}
            onOpenChange={onOpenChange}
            open
            toolsContent={() => null}
            workflowDialog={() => null}
        />
    );

beforeEach(() => {
    hoisted.copilotEnabled = true;

    windowResizeObserver();
});

afterEach(() => {
    resetAll();
    vi.clearAllMocks();
});

describe('McpServerSheet', () => {
    it('shows the server name and its tabs', () => {
        renderSheet();

        expect(screen.getByText('Sales Server', {selector: 'strong'})).toBeInTheDocument();
        expect(screen.getByText('Tabs for Sales Server')).toBeInTheDocument();
    });

    it('hides the Copilot button when the sheet has no Copilot source', () => {
        renderSheet();

        expect(screen.queryByRole('button', {name: 'Open Copilot panel'})).not.toBeInTheDocument();
    });

    it('hides the Copilot button when Copilot is turned off', () => {
        hoisted.copilotEnabled = false;

        renderSheet({copilotSource: Source.MCP_SERVER});

        expect(screen.queryByRole('button', {name: 'Open Copilot panel'})).not.toBeInTheDocument();
    });

    it('opens Copilot in build mode for the server and restores the previous conversation on close', async () => {
        useCopilotStore.getState().setContext({mode: MODE.ASK, parameters: {}, source: Source.DATA_TABLE});

        renderSheet({copilotSource: Source.MCP_SERVER});

        await userEvent.click(screen.getByRole('button', {name: 'Open Copilot panel'}));

        expect(screen.getByText('Copilot panel')).toBeInTheDocument();
        expect(useCopilotStore.getState().context).toEqual({
            mode: MODE.BUILD,
            parameters: {mcpServerId: '7'},
            source: Source.MCP_SERVER,
        });

        await userEvent.click(screen.getByRole('button', {name: 'Close Copilot'}));

        expect(screen.queryByText('Copilot panel')).not.toBeInTheDocument();
        expect(useCopilotStore.getState().context.source).toBe(Source.DATA_TABLE);
    });

    it('restores the previous conversation when the sheet closes with Copilot open', async () => {
        const onOpenChange = vi.fn();

        useCopilotStore.getState().setContext({mode: MODE.ASK, parameters: {}, source: Source.DATA_TABLE});

        renderSheet({copilotSource: Source.MCP_SERVER, onOpenChange});

        await userEvent.click(screen.getByRole('button', {name: 'Open Copilot panel'}));
        await userEvent.keyboard('{Escape}');

        expect(onOpenChange).toHaveBeenCalledWith(false);
        expect(useCopilotStore.getState().context.source).toBe(Source.DATA_TABLE);
    });
});
