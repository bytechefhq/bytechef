import {type RefObject, useEffect} from 'react';

const isTypingTarget = (target: EventTarget | null) =>
    target instanceof HTMLElement &&
    (target.isContentEditable || ['INPUT', 'SELECT', 'TEXTAREA'].includes(target.tagName));

// A dialog, menu or popover owns its keys (a menu's typeahead, for one), and the search box sits behind it.
const OVERLAY_SELECTOR = '[role="alertdialog"], [role="dialog"], [role="listbox"], [role="menu"]';

const isInsideOverlay = (target: EventTarget | null) =>
    (target instanceof Element && !!target.closest(OVERLAY_SELECTOR)) || !!document.querySelector(OVERLAY_SELECTOR);

/** Pressing `/` anywhere on the page, outside a text field or an overlay, focuses the list's search box. */
export const useSlashToSearch = (searchInputRef: RefObject<HTMLInputElement | null>) => {
    useEffect(() => {
        const handleKeyDown = (event: KeyboardEvent) => {
            const searchInput = searchInputRef.current;

            if (
                event.key !== '/' ||
                event.metaKey ||
                event.ctrlKey ||
                event.defaultPrevented ||
                !searchInput ||
                isTypingTarget(event.target) ||
                isInsideOverlay(event.target)
            ) {
                return;
            }

            event.preventDefault();

            searchInput.focus();
        };

        document.addEventListener('keydown', handleKeyDown);

        return () => document.removeEventListener('keydown', handleKeyDown);
    }, [searchInputRef]);
};
