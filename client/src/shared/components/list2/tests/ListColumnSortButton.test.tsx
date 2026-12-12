import {render, screen, userEvent} from '@/shared/util/test-utils';
import {describe, expect, it, vi} from 'vitest';

import ListColumnSortButton from '../ListColumnSortButton';

type SortKeyType = 'modified' | 'name';

const directionLabel = (key: SortKeyType, direction: 'asc' | 'desc') => {
    if (key === 'name') {
        return direction === 'asc' ? 'A to Z' : 'Z to A';
    }

    return direction === 'asc' ? 'Oldest first' : 'Newest first';
};

const renderButton = (sortKey: SortKeyType, onSortClick = vi.fn()) =>
    render(
        <ListColumnSortButton<SortKeyType>
            defaultDirection={sortKey === 'name' ? 'asc' : 'desc'}
            directionLabel={directionLabel}
            label={sortKey === 'name' ? 'Name' : 'Modified'}
            onSortClick={onSortClick}
            sort={{direction: 'asc', key: 'name'}}
            sortKey={sortKey}
        />
    );

describe('ListColumnSortButton', () => {
    it('offers the reverse direction on the active column', () => {
        renderButton('name');

        expect(screen.getByRole('button', {name: 'Name: sort z to a'})).toHaveAttribute('aria-pressed', 'true');
    });

    it('offers its default direction on an inactive column and reports the click', async () => {
        const onSortClick = vi.fn();

        renderButton('modified', onSortClick);

        const button = screen.getByRole('button', {name: 'Modified: sort newest first'});

        expect(button).toHaveAttribute('aria-pressed', 'false');

        await userEvent.click(button);

        expect(onSortClick).toHaveBeenCalledWith('modified');
    });
});
