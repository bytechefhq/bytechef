import {render, screen, userEvent} from '@/shared/util/test-utils';
import {describe, expect, it, vi} from 'vitest';

import {type ServerListEntryI} from '../../utils/serverStatus';
import ServerList from '../ServerList';
import ServerListSkeleton from '../ServerListSkeleton';

const renderList = (overrides: Partial<Parameters<typeof ServerList>[0]> = {}) => {
    const onClearListFilters = vi.fn();
    const onColumnSortClick = vi.fn();

    render(
        <ServerList
            emptyStatusMessages={{
                all: 'No MCP servers.',
                attention: 'Every enabled MCP server has tools.',
                disabled: 'No MCP server is disabled.',
                enabled: 'No MCP server is enabled.',
            }}
            listLabel="MCP servers"
            listSearchText=""
            onClearListFilters={onClearListFilters}
            onColumnSortClick={onColumnSortClick}
            renderServer={(server: ServerListEntryI) => <li key={server.id}>{server.name}</li>}
            servers={[{enabled: true, id: '1', name: 'Support Desk', toolCount: 2}]}
            sort={{direction: 'asc', key: 'name'}}
            statusFilter="all"
            toolsLabel="Tools"
            {...overrides}
        />
    );

    return {onClearListFilters, onColumnSortClick};
};

describe('ServerList', () => {
    it('lists the servers under sortable column headers', async () => {
        const {onColumnSortClick} = renderList();

        expect(screen.getByRole('list', {name: 'MCP servers'})).toHaveTextContent('Support Desk');

        await userEvent.click(screen.getByRole('button', {name: 'Tools: sort most first'}));

        expect(onColumnSortClick).toHaveBeenCalledWith('tools');
        expect(screen.getByRole('button', {name: 'Name: sort z to a'})).toHaveAttribute('aria-pressed', 'true');
    });

    it('explains an empty status and offers to show everything', async () => {
        const {onClearListFilters} = renderList({servers: [], statusFilter: 'attention'});

        expect(screen.getByText('Every enabled MCP server has tools.')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Show all'}));

        expect(onClearListFilters).toHaveBeenCalled();
    });

    it('names the search that matched nothing and offers to clear it with the status', () => {
        renderList({listSearchText: ' billing ', servers: [], statusFilter: 'disabled'});

        expect(screen.getByText('No MCP servers match “billing”.')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Clear search and status'})).toBeInTheDocument();
    });

    it('shows a busy placeholder while loading', () => {
        render(<ServerListSkeleton label="Loading MCP servers" toolsLabel="Tools" />);

        expect(screen.getByLabelText('Loading MCP servers')).toHaveAttribute('aria-busy', 'true');
    });
});
