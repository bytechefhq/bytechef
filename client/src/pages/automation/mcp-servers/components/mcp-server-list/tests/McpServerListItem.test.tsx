import {LIST_ROW_ARRIVED_CLASS_NAME} from '@/shared/hooks/useListArrival';
import {McpServer} from '@/shared/middleware/graphql';
import {render, screen} from '@/shared/util/test-utils';
import userEvent from '@testing-library/user-event';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import McpServerListItem from '../McpServerListItem';

const hoisted = vi.hoisted(() => ({
    edition: 'EE',
    environmentsResult: {
        data: {
            environments: [
                {id: '0', name: 'Development'},
                {id: '1', name: 'Staging'},
            ],
        },
    } as {
        data: {environments: {id: string; name: string}[]} | undefined;
    },
    invalidateQueriesMock: vi.fn(),
    promotionDialogProps: [] as unknown[],
}));

vi.mock('@tanstack/react-query', async (importOriginal) => {
    const actual = await importOriginal<typeof import('@tanstack/react-query')>();

    return {
        ...actual,
        useQueryClient: () => ({invalidateQueries: hoisted.invalidateQueriesMock}),
    };
});

vi.mock('@/shared/middleware/graphql', async (importOriginal) => {
    const actual = await importOriginal<typeof import('@/shared/middleware/graphql')>();

    return {
        ...actual,
        useDeleteWorkspaceMcpServerMutation: () => ({mutate: vi.fn()}),
        useEnvironmentsQuery: () => hoisted.environmentsResult,
        useUpdateMcpServerMutation: () => ({mutate: vi.fn()}),
        useUpdateMcpServerTagsMutation: () => ({mutate: vi.fn()}),
    };
});

vi.mock('@/shared/hooks/useHasWorkspaceScope', () => ({
    useHasWorkspaceScope: () => true,
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: (selector: (state: Record<string, unknown>) => unknown) => selector({currentWorkspaceId: 1}),
}));

vi.mock('@/shared/stores/useApplicationInfoStore', () => ({
    useApplicationInfoStore: (selector: (state: Record<string, unknown>) => unknown) =>
        selector({application: {edition: hoisted.edition}}),
}));

vi.mock('@/components/Tooltip/Tooltip', () => ({
    Tooltip: ({children}: {children: React.ReactNode}) => <>{children}</>,
    TooltipContent: ({children}: {children: React.ReactNode}) => <div>{children}</div>,
    TooltipTrigger: ({children}: {children: React.ReactNode}) => <div>{children}</div>,
}));

vi.mock('@/components/DropdownMenu/DropdownMenu', () => ({
    DropdownMenu: ({children}: {children: React.ReactNode}) => <div>{children}</div>,
    DropdownMenuContent: ({children}: {children: React.ReactNode}) => <div>{children}</div>,
    DropdownMenuItem: ({
        children,
        label,
        onClick,
    }: {
        children?: React.ReactNode;
        label?: string;
        onClick?: () => void;
    }) => (
        <button onClick={onClick} type="button">
            {label ?? children}
        </button>
    ),
    DropdownMenuSeparator: () => <hr />,
    DropdownMenuTrigger: ({children}: {children: React.ReactNode}) => <div>{children}</div>,
}));

vi.mock('@/ee/shared/components/environment-promotion/EnvironmentPromotionDialog', () => ({
    default: (props: Record<string, unknown>) => {
        hoisted.promotionDialogProps.push(props);

        return (
            <div data-testid="environment-promotion-dialog">
                <button onClick={props.onClose as () => void} type="button">
                    close
                </button>

                <button onClick={() => (props.onPromoted as (result: unknown) => void)?.({})} type="button">
                    promote
                </button>
            </div>
        );
    },
}));

const mcpServer = {
    enabled: true,
    environmentId: '1',
    id: 's1',
    mcpComponents: [],
    name: 'My MCP Server',
    tags: [],
} as unknown as McpServer;

describe('McpServerListItem', () => {
    beforeEach(() => {
        hoisted.edition = 'EE';
        hoisted.invalidateQueriesMock.mockReset();
        hoisted.promotionDialogProps.length = 0;
        hoisted.environmentsResult.data = {
            environments: [
                {id: '0', name: 'Development'},
                {id: '1', name: 'Staging'},
            ],
        };
    });

    it('hides the Promote to environment menu item when fewer than two environments exist', () => {
        hoisted.environmentsResult.data = {environments: [{id: '0', name: 'Development'}]};

        render(<McpServerListItem mcpServer={mcpServer} onSelect={vi.fn()} selected={false} />);

        expect(screen.queryByText('Promote to environment…')).not.toBeInTheDocument();
    });

    it('shows Promote to environment as an Enterprise Edition feature on CE', async () => {
        hoisted.edition = 'CE';

        const user = userEvent.setup();

        render(<McpServerListItem mcpServer={mcpServer} onSelect={vi.fn()} selected={false} />);

        expect(screen.getByText('EE')).toBeInTheDocument();

        await user.click(screen.getByText('Promote to environment…'));

        expect(screen.queryByTestId('environment-promotion-dialog')).not.toBeInTheDocument();
    });

    it('mounts the dialog on click and unmounts it on close, passing the correct resourceType and ids', async () => {
        const user = userEvent.setup();

        render(<McpServerListItem mcpServer={mcpServer} onSelect={vi.fn()} selected={false} />);

        expect(screen.queryByTestId('environment-promotion-dialog')).not.toBeInTheDocument();

        await user.click(screen.getByText('Promote to environment…'));

        expect(await screen.findByTestId('environment-promotion-dialog')).toBeInTheDocument();
        expect(hoisted.promotionDialogProps.at(-1)).toMatchObject({
            resourceType: 'MCP_SERVER',
            sourceEnvironmentId: 1,
            sourceId: 's1',
            sourceName: 'My MCP Server',
            targetListPath: '/automation/mcp-servers',
        });

        await user.click(screen.getByText('close'));

        expect(screen.queryByTestId('environment-promotion-dialog')).not.toBeInTheDocument();
    });

    it('invalidates the workspaceMcpServers query when onPromoted fires', async () => {
        const user = userEvent.setup();

        render(<McpServerListItem mcpServer={mcpServer} onSelect={vi.fn()} selected={false} />);

        await user.click(screen.getByText('Promote to environment…'));

        await user.click(await screen.findByText('promote'));

        expect(hoisted.invalidateQueriesMock).toHaveBeenCalledWith({queryKey: ['workspaceMcpServers']});
    });

    it('opens the server details when the server name or the row is clicked', async () => {
        const user = userEvent.setup();
        const onSelect = vi.fn();

        render(<McpServerListItem mcpServer={mcpServer} onSelect={onSelect} selected={false} />);

        await user.click(screen.getByRole('button', {name: 'My MCP Server'}));

        expect(onSelect).toHaveBeenCalledTimes(1);

        await user.click(screen.getAllByRole('presentation')[0]);

        expect(onSelect).toHaveBeenCalledTimes(2);
    });

    it('does not open the server details when a menu item is clicked', async () => {
        const user = userEvent.setup();
        const onSelect = vi.fn();

        render(<McpServerListItem mcpServer={mcpServer} onSelect={onSelect} selected={false} />);

        await user.click(screen.getByText('Promote to environment…'));

        expect(onSelect).not.toHaveBeenCalled();
    });

    it('marks the row as current while its details are open', () => {
        render(<McpServerListItem mcpServer={mcpServer} onSelect={vi.fn()} selected />);

        expect(screen.getAllByRole('presentation')[0]).toHaveAttribute('aria-current', 'true');
    });

    it('marks and highlights the row the Command Bar arrived at', () => {
        const {container} = render(
            <McpServerListItem arrived mcpServer={mcpServer} onSelect={vi.fn()} selected={false} />
        );

        const row = container.querySelector('[data-list-arrival]');

        expect(row).not.toBeNull();
        expect(row).toHaveClass(LIST_ROW_ARRIVED_CLASS_NAME);
    });

    it('leaves a row the Command Bar did not arrive at unmarked', () => {
        const {container} = render(<McpServerListItem mcpServer={mcpServer} onSelect={vi.fn()} selected={false} />);

        expect(container.querySelector('[data-list-arrival]')).toBeNull();
        expect(container.querySelector('[role="presentation"]')).not.toHaveClass(LIST_ROW_ARRIVED_CLASS_NAME);
    });
});
