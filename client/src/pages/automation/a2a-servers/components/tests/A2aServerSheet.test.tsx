import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import {MODE, Source, useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import {A2aServer} from '@/shared/middleware/graphql';
import {render, resetAll, screen, userEvent, windowResizeObserver} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import A2aServerSheet from '../A2aServerSheet';

const hoisted = vi.hoisted(() => ({
    copilotEnabled: true,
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
        selector({ai: {copilot: {enabled: hoisted.copilotEnabled}}}),
}));

vi.mock('@/shared/components/copilot/CopilotPanel', () => ({
    default: ({open}: {open: boolean}) => (open ? <div>Copilot panel</div> : null),
}));

vi.mock('@/components/Tooltip/Tooltip', () => ({
    Tooltip: ({children}: {children: React.ReactNode}) => <>{children}</>,
    TooltipContent: ({children}: {children: React.ReactNode}) => <div>{children}</div>,
    TooltipTrigger: ({children}: {children: React.ReactNode}) => <>{children}</>,
}));

vi.mock('../a2a-project-list/A2aProjectList', () => ({
    default: () => <div>Workflow skills</div>,
}));

vi.mock('../A2aServerConnect', () => ({
    default: () => null,
}));

vi.mock('../A2aServerWorkflowDialog', () => ({
    default: () => null,
}));

const a2aServer = {id: '12', name: 'Support Agents'} as A2aServer;

const renderSheet = () => render(<A2aServerSheet a2aServer={a2aServer} onOpenChange={vi.fn()} open />);

beforeEach(() => {
    hoisted.copilotEnabled = true;

    windowResizeObserver();
});

afterEach(() => {
    resetAll();
    vi.clearAllMocks();
});

describe('A2aServerSheet', () => {
    it('opens the A2A server Copilot in build mode for the open server', async () => {
        useCopilotStore.getState().setContext({mode: MODE.ASK, parameters: {}, source: Source.DATA_TABLE});

        renderSheet();

        await userEvent.click(screen.getByRole('button', {name: 'Open Copilot panel'}));

        expect(screen.getByText('Copilot panel')).toBeInTheDocument();
        expect(useCopilotStore.getState().context).toEqual({
            mode: MODE.BUILD,
            parameters: {a2aServerId: '12'},
            source: Source.A2A_SERVER,
        });
    });

    it('hides the Copilot button when Copilot is turned off', () => {
        hoisted.copilotEnabled = false;

        renderSheet();

        expect(screen.queryByRole('button', {name: 'Open Copilot panel'})).not.toBeInTheDocument();
    });

    it('refreshes the server, its projects and its skills after an A2A server Copilot turn', () => {
        renderSheet();

        useCopilotPostTurnRegistry.getState().runFor(Source.A2A_SERVER);

        expect(hoisted.invalidateQueries).toHaveBeenCalledWith({queryKey: ['a2aServers']});
        expect(hoisted.invalidateQueries).toHaveBeenCalledWith({queryKey: ['a2aProjectsByServerId']});
        expect(hoisted.invalidateQueries).toHaveBeenCalledWith({queryKey: ['a2aProjectWorkflowsByA2aProjectId']});
    });

    it('stops refreshing once the sheet closes', () => {
        const {unmount} = renderSheet();

        unmount();

        useCopilotPostTurnRegistry.getState().runFor(Source.A2A_SERVER);

        expect(hoisted.invalidateQueries).not.toHaveBeenCalled();
    });
});
