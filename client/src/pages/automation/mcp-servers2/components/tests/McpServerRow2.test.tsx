import {McpServer} from '@/shared/middleware/graphql';
import {render, screen} from '@/shared/util/test-utils';
import {ReactNode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import McpServerRow2 from '../McpServerRow2';

const hoisted = vi.hoisted(() => ({
    grantedScopes: [] as string[],
    sheetProps: undefined as Record<string, unknown> | undefined,
}));

vi.mock('@/shared/hooks/useHasWorkspaceScope', () => ({
    useHasWorkspaceScope: (_workspaceId: number | undefined, scope: string) => hoisted.grantedScopes.includes(scope),
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: (selector: (state: Record<string, unknown>) => unknown) => selector({currentWorkspaceId: 1}),
}));

vi.mock('@/pages/automation/mcp-servers/components/mcp-server-list/hooks/useMcpServerListItem', () => ({
    default: () => ({
        handleDeleteClick: vi.fn(),
        handleOnCheckedChange: vi.fn(),
        isEnablePending: false,
        isPending: false,
        setShowDeleteDialog: vi.fn(),
        setShowEditDialog: vi.fn(),
        setShowPromotionDialog: vi.fn(),
        showDeleteDialog: false,
        showEditDialog: false,
        showPromotionDialog: false,
        updateMcpServerTagsMutation: {mutate: vi.fn()},
    }),
}));

vi.mock('@/shared/components/TagList', () => ({
    default: ({readOnly}: {readOnly?: boolean}) => <span data-read-only={String(!!readOnly)} data-testid="tag-list" />,
}));

vi.mock('@/pages/automation/servers2/components/ServerRow', () => ({
    default: ({
        enabledChangeDisabled,
        menu,
        tags,
    }: {
        enabledChangeDisabled?: boolean;
        menu: ReactNode;
        tags: ReactNode;
    }) => (
        <div>
            {menu}

            {tags}

            <input aria-label="Enable server" disabled={!!enabledChangeDisabled} type="checkbox" />
        </div>
    ),
}));

vi.mock('@/shared/components/mcp-server/McpServerSheet', () => ({
    default: (props: Record<string, unknown>) => {
        hoisted.sheetProps = props;

        return null;
    },
}));

vi.mock('@/pages/automation/mcp-servers/components/McpServerDialog', () => ({default: () => null}));

const mcpServer = {
    enabled: true,
    environmentId: '0',
    id: '5',
    name: 'Sales tools',
    tags: [],
    url: 'https://example.com/mcp',
} as unknown as McpServer;

const renderRow = () =>
    render(
        <McpServerRow2
            arrived
            mcpServer={mcpServer}
            mcpServerToolsTabEnabled={false}
            needsAttention={false}
            onRefresh={vi.fn()}
            toolCount={1}
        />
    );

beforeEach(() => {
    hoisted.grantedScopes = [];
    hoisted.sheetProps = undefined;
});

describe('McpServerRow2', () => {
    it('lets a member with MCP_EDIT and MCP_DELETE manage the server', () => {
        hoisted.grantedScopes = ['MCP_DELETE', 'MCP_EDIT'];

        renderRow();

        expect(screen.getByRole('button', {name: 'MCP Server Actions'})).toBeInTheDocument();
        expect(screen.getByTestId('tag-list')).toHaveAttribute('data-read-only', 'false');
        expect(screen.getByRole('checkbox', {name: 'Enable server'})).toBeEnabled();
        expect(hoisted.sheetProps).toMatchObject({canEdit: true});
    });

    it('hides the menu and locks the tags, the switch and the sheet without MCP_EDIT and MCP_DELETE', () => {
        renderRow();

        expect(screen.queryByRole('button', {name: 'MCP Server Actions'})).not.toBeInTheDocument();
        expect(screen.getByTestId('tag-list')).toHaveAttribute('data-read-only', 'true');
        expect(screen.getByRole('checkbox', {name: 'Enable server'})).toBeDisabled();
        expect(hoisted.sheetProps).toMatchObject({canEdit: false});
    });

    it('keeps the menu for a member who may only delete the server', () => {
        hoisted.grantedScopes = ['MCP_DELETE'];

        renderRow();

        expect(screen.getByRole('button', {name: 'MCP Server Actions'})).toBeInTheDocument();
        expect(screen.getByRole('checkbox', {name: 'Enable server'})).toBeDisabled();
    });
});
