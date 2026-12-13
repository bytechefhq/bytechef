import {ApiCollection} from '@/ee/shared/middleware/automation/api-platform';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {describe, expect, it, vi} from 'vitest';

import ApiCollectionList from '../ApiCollectionList';

vi.mock('../ApiCollectionListItem', () => ({
    default: ({
        apiCollection,
        onSelect,
        selected,
    }: {
        apiCollection: ApiCollection;
        onSelect: () => void;
        selected: boolean;
    }) => (
        <button aria-pressed={selected} onClick={onSelect}>
            {apiCollection.name}
        </button>
    ),
}));

vi.mock('../ApiCollectionSheet', () => ({
    default: ({apiCollection, onOpenChange}: {apiCollection: ApiCollection; onOpenChange: (open: boolean) => void}) => (
        <div aria-label={`${apiCollection.name} details`} role="dialog">
            <button onClick={() => onOpenChange(false)}>Close</button>
        </div>
    ),
}));

const API_COLLECTIONS = [
    {id: 4, name: 'Public API'},
    {id: 5, name: 'Internal API'},
] as ApiCollection[];

describe('ApiCollectionList', () => {
    it('opens the details sheet of the arrived API collection only', () => {
        render(<ApiCollectionList apiCollections={API_COLLECTIONS} arrivedApiCollectionId="5" />);

        expect(screen.getByRole('dialog', {name: 'Internal API details'})).toBeInTheDocument();
        expect(screen.queryByRole('dialog', {name: 'Public API details'})).not.toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Internal API'})).toHaveAttribute('aria-pressed', 'true');
    });

    it('opens and closes the details sheet when the user selects an API collection', async () => {
        render(<ApiCollectionList apiCollections={API_COLLECTIONS} />);

        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Public API'}));

        expect(screen.getByRole('dialog', {name: 'Public API details'})).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Close'}));

        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
});
