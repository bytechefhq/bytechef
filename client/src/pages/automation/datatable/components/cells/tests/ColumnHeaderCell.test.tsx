import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {render, resetAll, screen, userEvent, windowResizeObserver} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import ColumnHeaderCell from '../ColumnHeaderCell';

beforeEach(() => {
    windowResizeObserver();
});

afterEach(() => {
    resetAll();
    vi.clearAllMocks();
});

describe('ColumnHeaderCell', () => {
    const defaultProps = {
        columnId: 'col-123',
        columnName: 'Test Column',
        onDelete: vi.fn(),
        onRename: vi.fn(),
    };

    describe('rendering', () => {
        it('should render the column name', () => {
            render(<ColumnHeaderCell {...defaultProps} />);

            expect(screen.getByText('Test Column')).toBeInTheDocument();
        });

        it('should render the menu button with correct aria-label', () => {
            render(<ColumnHeaderCell {...defaultProps} />);

            expect(screen.getByRole('button', {name: 'Column Test Column menu'})).toBeInTheDocument();
        });

        it('should have title attribute on column name span', () => {
            render(<ColumnHeaderCell {...defaultProps} />);

            const columnNameSpan = screen.getByText('Test Column');

            expect(columnNameSpan).toHaveAttribute('title', 'Test Column');
        });
    });

    describe('file columns', () => {
        it('shows a file icon for file columns only', () => {
            const {rerender} = render(<ColumnHeaderCell {...defaultProps} isFileColumn />);

            expect(screen.getByRole('img', {name: 'File column'})).toBeInTheDocument();

            rerender(<ColumnHeaderCell {...defaultProps} />);

            expect(screen.queryByRole('img', {name: 'File column'})).not.toBeInTheDocument();
        });
    });

    describe('link columns', () => {
        it('shows a link icon for link columns', async () => {
            const user = userEvent.setup();

            render(
                <TooltipProvider>
                    <ColumnHeaderCell {...defaultProps} linkTargetTableName="customers" />
                </TooltipProvider>
            );

            const linkIcon = screen.getByRole('img', {name: 'Links to customers'});

            expect(linkIcon).toBeInTheDocument();

            await user.hover(linkIcon);

            expect((await screen.findAllByText('customers')).length).toBeGreaterThan(0);
        });

        it('does not show a link icon for other columns', () => {
            render(<ColumnHeaderCell {...defaultProps} />);

            expect(screen.queryByRole('img')).not.toBeInTheDocument();
        });
    });

    describe('dropdown menu', () => {
        it('should show rename and delete options when menu is opened', async () => {
            const user = userEvent.setup();

            render(<ColumnHeaderCell {...defaultProps} />);

            const menuButton = screen.getByRole('button', {name: 'Column Test Column menu'});

            await user.click(menuButton);

            expect(screen.getByText('Rename')).toBeInTheDocument();
            expect(screen.getByText('Delete')).toBeInTheDocument();
        });

        it('should render with the design-system DropdownMenu', async () => {
            const user = userEvent.setup();

            render(<ColumnHeaderCell {...defaultProps} />);

            await user.click(screen.getByRole('button', {name: 'Column Test Column menu'}));

            expect(screen.getByRole('menu')).toHaveClass('bg-surface-neutral-primary');
            expect(screen.getByRole('menuitem', {name: 'Rename'})).toBeInTheDocument();
            expect(screen.getByRole('menuitem', {name: 'Delete'})).toHaveClass('text-content-destructive-primary');
        });

        it('should call onRename with correct arguments when rename is clicked', async () => {
            const user = userEvent.setup();
            const mockOnRename = vi.fn();

            render(<ColumnHeaderCell {...defaultProps} onRename={mockOnRename} />);

            const menuButton = screen.getByRole('button', {name: 'Column Test Column menu'});

            await user.click(menuButton);

            const renameOption = screen.getByText('Rename');

            await user.click(renameOption);

            expect(mockOnRename).toHaveBeenCalledWith('col-123', 'Test Column');
        });

        it('should call onDelete with correct arguments when delete is clicked', async () => {
            const user = userEvent.setup();
            const mockOnDelete = vi.fn();

            render(<ColumnHeaderCell {...defaultProps} onDelete={mockOnDelete} />);

            const menuButton = screen.getByRole('button', {name: 'Column Test Column menu'});

            await user.click(menuButton);

            const deleteOption = screen.getByText('Delete');

            await user.click(deleteOption);

            expect(mockOnDelete).toHaveBeenCalledWith('col-123', 'Test Column');
        });
    });

    describe('read-only', () => {
        it('should hide the column menu when readOnly is true', () => {
            render(<ColumnHeaderCell {...defaultProps} readOnly />);

            expect(screen.getByText('Test Column')).toBeInTheDocument();
            expect(screen.queryByRole('button', {name: 'Column Test Column menu'})).not.toBeInTheDocument();
        });
    });

    describe('different column names', () => {
        it('should handle column name with special characters', () => {
            render(<ColumnHeaderCell {...defaultProps} columnName="Column with 'quotes' & symbols!" />);

            expect(screen.getByText("Column with 'quotes' & symbols!")).toBeInTheDocument();
        });

        it('should handle empty column name', () => {
            render(<ColumnHeaderCell {...defaultProps} columnName="" />);

            // With empty column name, we just check the button exists
            const menuButton = screen.getByRole('button');

            expect(menuButton).toBeInTheDocument();
        });
    });
});
