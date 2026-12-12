import {act, renderHook} from '@testing-library/react';
import {afterEach, describe, expect, it} from 'vitest';

import {useNewConnectionDialog} from '../useNewConnectionDialog';

const createButton = () => {
    const button = document.createElement('button');

    document.body.appendChild(button);

    return button;
};

describe('useNewConnectionDialog', () => {
    afterEach(() => {
        document.body.innerHTML = '';
    });

    it('should open the dialog and return focus to its opener on close', () => {
        const opener = createButton();
        const {result} = renderHook(() => useNewConnectionDialog());

        act(() => result.current.openNewConnectionDialog(opener));

        expect(result.current.newConnectionDialogOpen).toBe(true);

        act(() => result.current.handleNewConnectionDialogClose());

        expect(result.current.newConnectionDialogOpen).toBe(false);
        expect(document.activeElement).toBe(opener);
    });

    it('should return focus when it is still in the closing dialog', () => {
        const opener = createButton();
        const dialog = document.createElement('div');
        const dialogButton = document.createElement('button');

        dialog.setAttribute('role', 'dialog');
        dialog.appendChild(dialogButton);
        document.body.appendChild(dialog);

        const {result} = renderHook(() => useNewConnectionDialog());

        act(() => result.current.openNewConnectionDialog(opener));

        dialogButton.focus();

        act(() => result.current.handleNewConnectionDialogClose());

        expect(document.activeElement).toBe(opener);
    });

    it('should leave focus where the user moved it', () => {
        const opener = createButton();
        const searchInput = document.createElement('input');

        document.body.appendChild(searchInput);

        const {result} = renderHook(() => useNewConnectionDialog());

        act(() => result.current.openNewConnectionDialog(opener));

        searchInput.focus();

        act(() => result.current.handleNewConnectionDialogClose());

        expect(document.activeElement).toBe(searchInput);
    });

    it('should not focus an opener that left the page', () => {
        const opener = createButton();
        const {result} = renderHook(() => useNewConnectionDialog());

        act(() => result.current.openNewConnectionDialog(opener));

        opener.remove();

        act(() => result.current.handleNewConnectionDialogClose());

        expect(document.activeElement).toBe(document.body);
    });
});
