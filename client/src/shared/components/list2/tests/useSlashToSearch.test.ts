import {renderHook} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it} from 'vitest';

import {useSlashToSearch} from '../useSlashToSearch';

const pressKey = (target: EventTarget, init: KeyboardEventInit) => {
    const event = new KeyboardEvent('keydown', {bubbles: true, cancelable: true, ...init});

    target.dispatchEvent(event);

    return event;
};

describe('useSlashToSearch', () => {
    let searchInput: HTMLInputElement;

    beforeEach(() => {
        searchInput = document.createElement('input');

        document.body.appendChild(searchInput);
    });

    afterEach(() => {
        document.body.innerHTML = '';
    });

    it('should focus the search box on slash', () => {
        renderHook(() => useSlashToSearch({current: searchInput}));

        const event = pressKey(document.body, {key: '/'});

        expect(document.activeElement).toBe(searchInput);
        expect(event.defaultPrevented).toBe(true);
    });

    it('should ignore other keys and modified slashes', () => {
        renderHook(() => useSlashToSearch({current: searchInput}));

        pressKey(document.body, {key: 'a'});
        pressKey(document.body, {key: '/', metaKey: true});
        pressKey(document.body, {ctrlKey: true, key: '/'});

        expect(document.activeElement).toBe(document.body);
    });

    it('should leave a slash typed into another field alone', () => {
        const otherInput = document.createElement('textarea');

        document.body.appendChild(otherInput);

        renderHook(() => useSlashToSearch({current: searchInput}));

        otherInput.focus();

        const event = pressKey(otherInput, {key: '/'});

        expect(document.activeElement).toBe(otherInput);
        expect(event.defaultPrevented).toBe(false);
    });

    it('should leave the key to an open dialog', () => {
        const dialog = document.createElement('div');

        dialog.setAttribute('role', 'dialog');
        document.body.appendChild(dialog);

        renderHook(() => useSlashToSearch({current: searchInput}));

        pressKey(dialog, {key: '/'});

        expect(document.activeElement).toBe(document.body);
    });

    it('should do nothing without a search box', () => {
        renderHook(() => useSlashToSearch({current: null}));

        const event = pressKey(document.body, {key: '/'});

        expect(event.defaultPrevented).toBe(false);
    });

    it('should stop listening on unmount', () => {
        const {unmount} = renderHook(() => useSlashToSearch({current: searchInput}));

        unmount();

        pressKey(document.body, {key: '/'});

        expect(document.activeElement).toBe(document.body);
    });
});
