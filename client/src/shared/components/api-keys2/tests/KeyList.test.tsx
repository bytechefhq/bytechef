import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import KeyList from '@/shared/components/api-keys2/components/KeyList';
import KeyListSkeleton from '@/shared/components/api-keys2/components/KeyListSkeleton';
import {type KeyListItemI} from '@/shared/components/api-keys2/utils/keyList';
import {render, screen, userEvent, within} from '@/shared/util/test-utils';
import {type ReactNode} from 'react';
import {describe, expect, it, vi} from 'vitest';

const SIGNING_KEY: KeyListItemI = {
    createdBy: 'admin@example.com',
    createdDate: new Date(2026, 9, 19, 10, 0, 0),
    id: '7',
    keyValue: 'key-id-123',
    lastUsedDate: undefined,
    name: 'Production',
};

const renderKeyList = ({
    copyKeyLabel,
    onColumnSortClick = vi.fn(),
    renderMenuItems,
}: {
    copyKeyLabel?: string;
    onColumnSortClick?: () => void;
    renderMenuItems?: (item: KeyListItemI) => ReactNode;
} = {}) =>
    render(
        <TooltipProvider>
            <KeyList
                copyKeyLabel={copyKeyLabel}
                items={[SIGNING_KEY]}
                keyColumnLabel="Key ID"
                label="Signing keys"
                listSearchText=""
                onClearSearch={vi.fn()}
                onColumnSortClick={onColumnSortClick}
                pluralLabel="signing keys"
                renderMenuItems={renderMenuItems}
                sort={{direction: 'asc', key: 'name'}}
                viewTransitionPrefix="signing-key"
            />
        </TooltipProvider>
    );

describe('KeyList', () => {
    it('renders the column headers from the column definitions with sort buttons', async () => {
        const onColumnSortClick = vi.fn();

        renderKeyList({onColumnSortClick});

        expect(screen.getByText('Key ID')).toBeInTheDocument();
        expect(screen.getByText('Created by')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: /^Name: sort/})).toBeInTheDocument();
        expect(screen.getByRole('button', {name: /^Created: sort/})).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: /^Last used: sort/}));

        expect(onColumnSortClick).toHaveBeenCalledWith('lastUsed');
    });

    it('renders a row per key with its cells, view transition name and copy button', () => {
        renderKeyList({copyKeyLabel: 'Copy key ID'});

        const row = within(screen.getByRole('list', {name: 'Signing keys'})).getByRole('listitem');

        expect(row).toHaveAttribute('data-key-id', '7');
        expect(row.style.viewTransitionName).toBe('signing-key-7');
        expect(within(row).getByText('Production')).toBeInTheDocument();
        expect(within(row).getByText('key-id-123')).toHaveAttribute('title', 'key-id-123');
        expect(within(row).getByText('Oct 19, 2026')).toBeInTheDocument();
        expect(within(row).getByText('Never')).toBeInTheDocument();
        expect(within(row).getByText('admin@example.com')).toBeInTheDocument();
        expect(within(row).getByRole('button', {name: 'Copy key ID'})).toBeInTheDocument();
        expect(within(row).queryByRole('button', {name: 'More actions for Production'})).not.toBeInTheDocument();
    });

    it('opens the row menu with the items rendered for the key', async () => {
        renderKeyList({renderMenuItems: (item) => <span role="menuitem">{`Edit ${item.name}`}</span>});

        expect(screen.queryByRole('button', {name: 'Copy key ID'})).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'More actions for Production'}));

        expect(screen.getByRole('menuitem', {name: 'Edit Production'})).toBeInTheDocument();
    });
});

describe('KeyListSkeleton', () => {
    it('renders the column headers as plain text without sort buttons', () => {
        render(<KeyListSkeleton keyColumnLabel="Secret key" label="Loading API keys" />);

        const skeleton = screen.getByLabelText('Loading API keys');

        for (const header of ['Name', 'Secret key', 'Created', 'Last used', 'Created by']) {
            expect(within(skeleton).getByText(header)).toBeInTheDocument();
        }

        expect(within(skeleton).queryByRole('button')).not.toBeInTheDocument();
    });
});
