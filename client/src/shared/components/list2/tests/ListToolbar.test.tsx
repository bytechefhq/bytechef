import {render, screen, userEvent} from '@/shared/util/test-utils';
import {describe, expect, it, vi} from 'vitest';

import ListToolbar from '../ListToolbar';

type FilterType = 'all' | 'enabled';

type SortKeyType = 'name';

const renderToolbar = (groupProps: {groupLabel?: string; grouped?: boolean; onGroupedChange?: () => void}) =>
    render(
        <ListToolbar<FilterType, SortKeyType>
            counts={{all: 2, enabled: 1}}
            defaultSortDirections={{name: 'asc'}}
            filterLabels={{all: 'All', enabled: 'Enabled'}}
            filters={['all', 'enabled']}
            onFilterChange={vi.fn()}
            onSearchTextChange={vi.fn()}
            onSortChange={vi.fn()}
            searchInputRef={{current: null}}
            searchLabel="Search servers"
            searchPlaceholder="Search servers"
            searchText=""
            sort={{direction: 'asc', key: 'name'}}
            sortDirectionLabel={(key, direction) => (direction === 'asc' ? 'A to Z' : 'Z to A')}
            sortKeyLabels={{name: 'Name'}}
            sortKeys={['name']}
            statusFilter="all"
            {...groupProps}
        />
    );

describe('ListToolbar', () => {
    it('offers grouping when a group label is given', async () => {
        renderToolbar({groupLabel: 'Group by app', grouped: false, onGroupedChange: vi.fn()});

        await userEvent.click(screen.getByRole('button', {name: /^Filter and sort/}));

        expect(screen.getByRole('menuitemcheckbox', {name: 'Group by app'})).toBeInTheDocument();
    });

    it('leaves grouping out when no group label is given', async () => {
        renderToolbar({});

        await userEvent.click(screen.getByRole('button', {name: /^Filter and sort/}));

        expect(screen.getByRole('menuitemradio', {name: /Enabled/})).toBeInTheDocument();
        expect(screen.queryByRole('menuitemcheckbox')).not.toBeInTheDocument();
    });
});
