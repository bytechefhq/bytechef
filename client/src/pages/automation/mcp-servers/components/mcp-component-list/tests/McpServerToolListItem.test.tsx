import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {McpComponent, McpServer} from '@/shared/middleware/graphql';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import McpServerToolListItem from '../McpServerToolListItem';

const hoisted = vi.hoisted(() => ({
    componentDefinitions: [] as {icon?: string; name: string}[],
}));

vi.mock('@/shared/queries/automation/componentDefinitions.queries', () => ({
    useGetComponentDefinitionsQuery: () => ({data: hoisted.componentDefinitions}),
}));

vi.mock('../../mcp-component-dialog/McpComponentDialog', () => ({
    default: () => null,
}));

vi.mock('@/ee/pages/automation/mcp-servers/components/McpComponentRolesBadge', () => ({
    default: ({mcpComponentId}: {mcpComponentId: string}) => <span>{`roles of ${mcpComponentId}`}</span>,
}));

vi.mock('@/ee/pages/automation/mcp-servers/components/McpComponentRolesDialog', () => ({
    default: () => <div data-testid="mcp-component-roles-dialog" />,
}));

vi.mock('@/pages/automation/mcp-servers/components/mcp-component-list/McpComponentListItemDropdownMenu', () => ({
    default: ({onRolesClick}: {onRolesClick: () => void}) => (
        <button onClick={onRolesClick} type="button">
            Roles
        </button>
    ),
}));

vi.mock('react-inlinesvg', () => ({
    default: ({src}: {src: string}) => <span data-testid="row-icon">{src}</span>,
}));

const mcpServer = {id: '1', name: 'mcpserver1'} as McpServer;

const renderRow = (props: Parameters<typeof McpServerToolListItem>[0]) =>
    render(
        <TooltipProvider>
            <McpServerToolListItem {...props} />
        </TooltipProvider>
    );

const mcpComponent = (overrides: Record<string, unknown>) =>
    ({
        componentName: 'mcpClient',
        componentVersion: 1,
        id: '3',
        mcpServerId: '1',
        mcpTools: [{id: '9', name: 'mcpTools', parameters: {toolFilterType: 'all'}}],
        requiredAuthorities: [],
        title: 'MCP Client',
        ...overrides,
    }) as unknown as McpComponent;

describe('McpServerToolListItem', () => {
    beforeEach(() => {
        hoisted.componentDefinitions = [
            {icon: 'mcp-client.svg', name: 'mcpClient'},
            {icon: 'notion.svg', name: 'notion'},
        ];
    });

    it('shows the catalog title and the catalog component icon for a known server', () => {
        renderRow({
            connectionName: 'Notion work',
            mcpComponent: mcpComponent({}),
            mcpServer,
            mcpServerCatalogEntry: {component: 'notion', slug: 'notion', title: 'Notion'},
        });

        expect(screen.getByText('Notion')).toBeInTheDocument();
        expect(screen.getByText('Notion work')).toBeInTheDocument();
        expect(screen.getByTestId('row-icon')).toHaveTextContent('notion.svg');
        expect(screen.getByText('All tools')).toBeInTheDocument();
    });

    it('falls back to the connection name and the MCP Client icon for a server not in the catalog', () => {
        renderRow({
            connectionName: 'Internal tools',
            mcpComponent: mcpComponent({}),
            mcpServer,
            mcpServerCatalogEntry: null,
        });

        expect(screen.getByText('Internal tools')).toBeInTheDocument();
        expect(screen.getByTestId('row-icon')).toHaveTextContent('mcp-client.svg');
    });

    it('summarizes and always lists the included tools', () => {
        renderRow({
            mcpComponent: mcpComponent({
                mcpTools: [
                    {
                        id: '9',
                        name: 'mcpTools',
                        parameters: {toolFilterType: 'include', toolsToInclude: ['notion-search', 'notion-fetch']},
                    },
                ],
            }),
            mcpServer,
        });

        expect(screen.getByText('2 tools')).toBeInTheDocument();

        expect(screen.getByText('Included tools')).toBeInTheDocument();
        expect(screen.getByText('notion-search')).toBeInTheDocument();
        expect(screen.getByText('notion-fetch')).toBeInTheDocument();
    });

    it('summarizes the permissions per tool', () => {
        renderRow({
            mcpComponent: mcpComponent({
                mcpTools: [
                    {
                        id: '9',
                        name: 'mcpTools',
                        parameters: {
                            readOnlyToolsPermission: 'allow',
                            toolFilterType: 'permissions',
                            toolPermissions: {send: 'block'},
                            writeToolsPermission: 'allow',
                        },
                    },
                ],
            }),
            mcpServer,
        });

        expect(screen.getByText('Read-only: Allow, Write: Allow, 1 exception')).toBeInTheDocument();
        expect(screen.queryByText('Excluded tools')).not.toBeInTheDocument();
        expect(screen.getByText('Edit the component to see the permission of each tool.')).toBeInTheDocument();
    });

    it('shows the roles of the component and opens their dialog', async () => {
        renderRow({mcpComponent: mcpComponent({}), mcpServer});

        expect(screen.getByText('roles of 3')).toBeInTheDocument();
        expect(screen.queryByTestId('mcp-component-roles-dialog')).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Roles'}));

        expect(screen.getByTestId('mcp-component-roles-dialog')).toBeInTheDocument();
    });
});
