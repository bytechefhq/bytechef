import {render, screen, userEvent} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import McpComponentDialogServerSelectionStep from '../McpComponentDialogServerSelectionStep';

const hoisted = vi.hoisted(() => ({
    catalogEntries: [] as unknown[],
    componentDefinitions: [] as unknown[],
}));

vi.mock('@/shared/components/mcp-server/hooks/useMcpServerCatalogTab', () => ({
    default: () => ({catalogEntries: hoisted.catalogEntries, isMcpServerToolsTabEnabled: true}),
}));

vi.mock('@/shared/queries/automation/componentDefinitions.queries', () => ({
    useGetComponentDefinitionsQuery: () => ({data: hoisted.componentDefinitions, isLoading: false}),
}));

vi.mock('react-inlinesvg', () => ({
    default: ({src}: {src: string}) => <span data-testid="card-icon">{src}</span>,
}));

const MCP_CLIENT_DEFINITION = {icon: 'mcp-client.svg', name: 'mcpClient', title: 'MCP Client', version: 1};

describe('McpComponentDialogServerSelectionStep', () => {
    beforeEach(() => {
        hoisted.catalogEntries = [
            {component: 'notion', description: 'Official Notion MCP server', slug: 'notion', title: 'Notion'},
            {component: null, description: 'Linear issues', slug: 'linear', title: 'Linear'},
        ];
        hoisted.componentDefinitions = [MCP_CLIENT_DEFINITION, {icon: 'notion.svg', name: 'notion', version: 1}];
    });

    it('shows a card per catalog server and a final Custom MCP server card', () => {
        render(<McpComponentDialogServerSelectionStep onMcpServerSelect={vi.fn()} open />);

        expect(screen.getByText('Notion')).toBeInTheDocument();
        expect(screen.getByText('Official Notion MCP server')).toBeInTheDocument();
        expect(screen.getByText('Linear')).toBeInTheDocument();
        expect(screen.getByText('Custom MCP server')).toBeInTheDocument();
        expect(screen.getAllByTestId('card-icon').map((icon) => icon.textContent)).toEqual([
            'notion.svg',
            'mcp-client.svg',
        ]);
    });

    it('selects MCP Client with the catalog server when a catalog card is picked', async () => {
        const onMcpServerSelect = vi.fn();

        render(<McpComponentDialogServerSelectionStep onMcpServerSelect={onMcpServerSelect} open />);

        await userEvent.click(screen.getByText('Notion'));

        expect(onMcpServerSelect).toHaveBeenCalledWith(MCP_CLIENT_DEFINITION, 'notion', 'Notion');
    });

    it('selects MCP Client without a catalog server when the Custom MCP server card is picked', async () => {
        const onMcpServerSelect = vi.fn();

        render(<McpComponentDialogServerSelectionStep onMcpServerSelect={onMcpServerSelect} open />);

        await userEvent.click(screen.getByText('Custom MCP server'));

        expect(onMcpServerSelect).toHaveBeenCalledWith(MCP_CLIENT_DEFINITION, null, 'MCP Client');
    });

    it('filters catalog servers by the search term but keeps the Custom MCP server card', async () => {
        render(<McpComponentDialogServerSelectionStep onMcpServerSelect={vi.fn()} open />);

        await userEvent.type(screen.getByPlaceholderText('Search MCP servers by name...'), 'lin');

        expect(screen.queryByText('Notion')).not.toBeInTheDocument();
        expect(screen.getByText('Linear')).toBeInTheDocument();
        expect(screen.getByText('Custom MCP server')).toBeInTheDocument();
    });

    it('matches catalog servers by their description', async () => {
        render(<McpComponentDialogServerSelectionStep onMcpServerSelect={vi.fn()} open />);

        await userEvent.type(screen.getByPlaceholderText('Search MCP servers by name...'), 'issues');

        expect(screen.queryByText('Notion')).not.toBeInTheDocument();
        expect(screen.getByText('Linear')).toBeInTheDocument();
    });

    describe('with more catalog servers than fit on one page', () => {
        beforeEach(() => {
            hoisted.catalogEntries = Array.from({length: 65}, (_, index) => ({
                component: null,
                description: `Server number ${index + 1}`,
                slug: `server${index + 1}`,
                title: `Server ${index + 1}`,
            }));
        });

        it('shows the first page and the Custom MCP server card', () => {
            render(<McpComponentDialogServerSelectionStep onMcpServerSelect={vi.fn()} open />);

            expect(screen.getByText('Server 30')).toBeInTheDocument();
            expect(screen.queryByText('Server 31')).not.toBeInTheDocument();
            expect(screen.getByText('Custom MCP server')).toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Show more (35 more)'})).toBeInTheDocument();
        });

        it('shows the next page on Show more and hides the button once every server is shown', async () => {
            render(<McpComponentDialogServerSelectionStep onMcpServerSelect={vi.fn()} open />);

            await userEvent.click(screen.getByRole('button', {name: 'Show more (35 more)'}));

            expect(screen.getByText('Server 60')).toBeInTheDocument();
            expect(screen.queryByText('Server 61')).not.toBeInTheDocument();

            await userEvent.click(screen.getByRole('button', {name: 'Show more (5 more)'}));

            expect(screen.getByText('Server 65')).toBeInTheDocument();
            expect(screen.queryByRole('button', {name: /Show more/})).not.toBeInTheDocument();
        });

        it('pages the list inside a form without submitting the form', async () => {
            const onSubmit = vi.fn((event) => event.preventDefault());

            render(
                <form onSubmit={onSubmit}>
                    <McpComponentDialogServerSelectionStep onMcpServerSelect={vi.fn()} open />
                </form>
            );

            await userEvent.click(screen.getByRole('button', {name: 'Show more (35 more)'}));

            expect(screen.getByText('Server 60')).toBeInTheDocument();
            expect(onSubmit).not.toHaveBeenCalled();
        });

        it.each(['{Enter}', ' '])('selects a server from the keyboard with "%s"', async (key) => {
            const onMcpServerSelect = vi.fn();

            render(<McpComponentDialogServerSelectionStep onMcpServerSelect={onMcpServerSelect} open />);

            await userEvent.click(screen.getByRole('textbox', {name: 'Search MCP servers'}));

            const serverCard = screen.getByRole('button', {name: 'Server 1'});

            while (document.activeElement !== serverCard && document.activeElement !== document.body) {
                await userEvent.tab();
            }

            expect(serverCard).toHaveFocus();

            await userEvent.keyboard(key);

            expect(onMcpServerSelect).toHaveBeenCalledExactlyOnceWith(
                expect.objectContaining({name: 'mcpClient'}),
                expect.any(String),
                'Server 1'
            );
        });

        it('starts from the first page again when the search term changes', async () => {
            render(<McpComponentDialogServerSelectionStep onMcpServerSelect={vi.fn()} open />);

            await userEvent.click(screen.getByRole('button', {name: 'Show more (35 more)'}));

            await userEvent.type(screen.getByPlaceholderText('Search MCP servers by name...'), 'server');

            expect(screen.getByText('Server 30')).toBeInTheDocument();
            expect(screen.queryByText('Server 31')).not.toBeInTheDocument();
        });
    });
});
