import {MouseEvent} from 'react';

export default function openInPlace(event: MouseEvent, onOpen?: () => void): void {
    const opensElsewhere = event.ctrlKey || event.metaKey || event.shiftKey;

    if (!onOpen || opensElsewhere) {
        return;
    }

    event.preventDefault();

    onOpen();
}
