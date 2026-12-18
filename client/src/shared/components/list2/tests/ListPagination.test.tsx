import {render, screen, userEvent} from '@/shared/util/test-utils';
import {describe, expect, it, vi} from 'vitest';

import ListPagination from '../ListPagination';

describe('ListPagination', () => {
    it('shows the results range and the page buttons when there is more than one page', async () => {
        const onNextPage = vi.fn();

        render(
            <ListPagination
                label="Pages"
                onNextPage={onNextPage}
                onPreviousPage={vi.fn()}
                page={0}
                pageSize={20}
                totalElements={45}
                totalPages={3}
            />
        );

        expect(screen.getByText('Showing 1 to 20 of 45 results')).toBeInTheDocument();
        expect(screen.getByText('Page 1 of 3')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Previous'})).toBeDisabled();

        await userEvent.click(screen.getByRole('button', {name: 'Next'}));

        expect(onNextPage).toHaveBeenCalled();
    });

    it('shows only the results range when everything fits on one page', () => {
        render(
            <ListPagination
                label="Pages"
                onNextPage={vi.fn()}
                onPreviousPage={vi.fn()}
                page={0}
                pageSize={50}
                totalElements={39}
                totalPages={1}
            />
        );

        expect(screen.getByText('Showing 1 to 39 of 39 results')).toBeInTheDocument();
        expect(screen.queryByText('Page 1 of 1')).not.toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Next'})).not.toBeInTheDocument();
    });
});
