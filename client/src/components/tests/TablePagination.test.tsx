import {fireEvent, render, screen} from '@/shared/util/test-utils';
import {describe, expect, it, vi} from 'vitest';

import TablePagination from '../TablePagination';

const renderPagination = (pageNumber: number, onClick = vi.fn()) => {
    render(
        <TablePagination onClick={onClick} pageNumber={pageNumber} pageSize={20} totalElements={45} totalPages={3} />
    );

    return onClick;
};

describe('TablePagination', () => {
    it('opens the clicked page without following the link', () => {
        const onClick = renderPagination(0);

        const followedLink = fireEvent.click(screen.getByText('2'));

        expect(onClick).toHaveBeenCalledWith(1);
        expect(followedLink).toBe(false);
    });

    it('opens the next and previous page without following the link', () => {
        const onClick = renderPagination(1);

        expect(fireEvent.click(screen.getByLabelText('Go to next page'))).toBe(false);
        expect(onClick).toHaveBeenLastCalledWith(2);

        expect(fireEvent.click(screen.getByLabelText('Go to previous page'))).toBe(false);
        expect(onClick).toHaveBeenLastCalledWith(0);
    });
});
