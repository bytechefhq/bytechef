import {useRef, useState} from 'react';

export const useNewConnectionDialog = () => {
    const [newConnectionDialogOpen, setNewConnectionDialogOpen] = useState(false);

    const newConnectionOpenerRef = useRef<HTMLElement | null>(null);

    const openNewConnectionDialog = (opener?: HTMLElement) => {
        newConnectionOpenerRef.current = opener ?? null;

        setNewConnectionDialogOpen(true);
    };

    const handleNewConnectionDialogClose = () => {
        setNewConnectionDialogOpen(false);

        const opener = newConnectionOpenerRef.current;

        const focusedElement = document.activeElement;

        const focusWasLeftBehind =
            !focusedElement || focusedElement === document.body || !!focusedElement.closest('[role="dialog"]');

        if (opener?.isConnected && focusWasLeftBehind) {
            opener.focus();
        }
    };

    return {handleNewConnectionDialogClose, newConnectionDialogOpen, openNewConnectionDialog};
};
