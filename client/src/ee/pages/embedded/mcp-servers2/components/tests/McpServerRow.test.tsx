import {McpServer} from '@/shared/middleware/graphql';
import {render, screen} from '@/shared/util/test-utils';
import {ReactNode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import McpServerRow from '../McpServerRow';

const hoisted = vi.hoisted(() => ({
    grantedScopes: [] as string[],
    sheetProps: undefined as Record<string, unknown> | undefined,
    tenantAdmin: false,
}));

vi.mock('@/shared/hooks/useHasEmbeddedScope', () => ({
    useHasEmbeddedScope: (scope: string) => hoisted.grantedScopes.includes(scope),
}));

vi.mock('@/shared/hooks/useIsTenantAdmin', () => ({
    useIsTenantAdmin: () => hoisted.tenantAdmin,
}));

vi.mock('@/ee/pages/embedded/mcp-servers/components/mcp-server-list/hooks/useMcpServerListItem', () => ({
    default: () => ({
        handleDeleteClick: vi.fn(),
        handleOnCheckedChange: vi.fn(),
        isEnablePending: false,
        isPending: false,
        setShowDeleteDialog: vi.fn(),
        setShowEditDialog: vi.fn(),
        showDeleteDialog: false,
        showEditDialog: false,
        updateEmbeddedMcpServerTagsMutation: {mutate: vi.fn()},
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

vi.mock('@/ee/pages/embedded/mcp-servers/components/EmbeddedMcpServerSheet', () => ({
    default: (props: Record<string, unknown>) => {
        hoisted.sheetProps = props;

        return <div data-testid="sheet">{props.connectContent as ReactNode}</div>;
    },
}));

vi.mock('@/shared/components/mcp-server/McpServerConfigurationCode', () => ({
    default: ({codeSnippet}: {codeSnippet: string}) => <code>{codeSnippet}</code>,
}));

vi.mock('@/ee/pages/embedded/mcp-servers/components/McpServerDialog', () => ({default: () => null}));

const mcpServer = {
    enabled: true,
    id: '3',
    name: 'Support tools',
    tags: [],
    url: 'https://example.com/mcp/secret',
} as unknown as McpServer;

const renderRow = () =>
    render(<McpServerRow arrived mcpServer={mcpServer} needsAttention={false} onRefresh={vi.fn()} toolCount={2} />);

beforeEach(() => {
    hoisted.grantedScopes = [];
    hoisted.sheetProps = undefined;
    hoisted.tenantAdmin = false;
});

describe('McpServerRow', () => {
    it('lets a member with MCP_EDIT and MCP_DELETE manage the server and see its URL', () => {
        hoisted.grantedScopes = ['INTEGRATION_INSTANCE_CONFIGURATION_CREATE', 'MCP_DELETE', 'MCP_EDIT'];

        renderRow();

        expect(screen.getByRole('button', {name: 'MCP Server Actions'})).toBeInTheDocument();
        expect(screen.getByTestId('tag-list')).toHaveAttribute('data-read-only', 'false');
        expect(screen.getByRole('checkbox', {name: 'Enable server'})).toBeEnabled();
        expect(screen.getByText('https://example.com/mcp/secret')).toBeInTheDocument();
        expect(hoisted.sheetProps).toMatchObject({canAddWorkflows: true, canEdit: true});
    });

    it('hides the menu, locks the tags and the switch, and hides the URL without MCP_EDIT and MCP_DELETE', () => {
        renderRow();

        expect(screen.queryByRole('button', {name: 'MCP Server Actions'})).not.toBeInTheDocument();
        expect(screen.getByTestId('tag-list')).toHaveAttribute('data-read-only', 'true');
        expect(screen.getByRole('checkbox', {name: 'Enable server'})).toBeDisabled();
        expect(screen.queryByText('https://example.com/mcp/secret')).not.toBeInTheDocument();
        expect(screen.getByText('Only members who can edit this server can see its URL.')).toBeInTheDocument();
        expect(hoisted.sheetProps).toMatchObject({canAddWorkflows: false, canEdit: false});
    });

    it('keeps the menu for a member who may only delete the server', () => {
        hoisted.grantedScopes = ['MCP_DELETE'];

        renderRow();

        expect(screen.getByRole('button', {name: 'MCP Server Actions'})).toBeInTheDocument();
        expect(screen.getByRole('checkbox', {name: 'Enable server'})).toBeDisabled();
    });
});
