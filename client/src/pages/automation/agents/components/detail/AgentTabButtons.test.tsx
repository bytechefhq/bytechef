import {DropdownMenu, DropdownMenuContent} from '@/components/DropdownMenu/DropdownMenu';
import {fireEvent, render, screen} from '@testing-library/react';
import {describe, expect, it, vi} from 'vitest';

import AgentTabButtons from './AgentTabButtons';

const renderAgentTabButtons = (isDeletePending = false) => {
    const onDeleteClick = vi.fn();
    const onExportClick = vi.fn();
    const onOpenChange = vi.fn();
    const onShowEditDialog = vi.fn();
    const onShowVersionHistorySheet = vi.fn();

    render(
        <DropdownMenu onOpenChange={onOpenChange} open>
            <DropdownMenuContent>
                <AgentTabButtons
                    isDeletePending={isDeletePending}
                    onDeleteClick={onDeleteClick}
                    onExportClick={onExportClick}
                    onShowEditDialog={onShowEditDialog}
                    onShowVersionHistorySheet={onShowVersionHistorySheet}
                />
            </DropdownMenuContent>
        </DropdownMenu>
    );

    return {onDeleteClick, onExportClick, onOpenChange, onShowEditDialog, onShowVersionHistorySheet};
};

describe('AgentTabButtons', () => {
    it.each([
        ['Edit', 'onShowEditDialog'],
        ['Agent History', 'onShowVersionHistorySheet'],
        ['Export', 'onExportClick'],
        ['Delete', 'onDeleteClick'],
    ] as const)('runs the %s action and closes the menu', (label, handlerName) => {
        const handlers = renderAgentTabButtons();

        fireEvent.click(screen.getByRole('menuitem', {name: label}));

        expect(handlers[handlerName]).toHaveBeenCalledTimes(1);
        expect(handlers.onOpenChange).toHaveBeenCalledWith(false);
    });

    it('neither deletes nor closes the menu while the delete mutation is pending', () => {
        const {onDeleteClick, onOpenChange} = renderAgentTabButtons(true);

        const deleteItem = screen.getByRole('menuitem', {name: 'Delete'});

        fireEvent.click(deleteItem);

        expect(deleteItem).toHaveAttribute('aria-disabled', 'true');
        expect(onDeleteClick).not.toHaveBeenCalled();
        expect(onOpenChange).not.toHaveBeenCalled();
    });
});
