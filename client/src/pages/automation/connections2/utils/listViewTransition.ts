import {flushSync} from 'react-dom';

// Every connection row carries `data-connection-row`, so the list can count its rows before it animates them.
const CONNECTION_ROW_SELECTOR = '[data-connection-row]';

// Every row is captured as its own snapshot. Up to this many rows that is cheap; past it a change is shown at once.
const MAX_ANIMATED_ROW_COUNT = 60;

/**
 * Whether a change to the list should animate: the browser supports same-document view transitions and the list is
 * small enough to snapshot every row, both before and after the change. A change that can show more rows than are on
 * screen (a filter or search being cleared) passes the most rows it can show; a change that keeps the same rows (a row
 * opening) leaves it out, and the rows on screen are counted. Reduced motion is handled in CSS, where the animations
 * are switched off.
 */
export const shouldAnimateList = (maxRowCount?: number) =>
    typeof document !== 'undefined' &&
    typeof document.startViewTransition === 'function' &&
    (maxRowCount ?? document.querySelectorAll(CONNECTION_ROW_SELECTOR).length) <= MAX_ANIMATED_ROW_COUNT;

/**
 * Applies a state change inside a view transition, so each row glides from where it was to where it is now. Without
 * support the change is applied directly.
 */
export const runListViewTransition = (update: () => void, maxRowCount?: number) => {
    if (!shouldAnimateList(maxRowCount)) {
        update();

        return;
    }

    document.startViewTransition(() => {
        flushSync(update);
    });
};

/**
 * The motion for the list, mounted only while the page is: rows that stay move and resize, rows that leave fade out
 * quickly, rows that arrive fade in just after. The page itself does not crossfade, so the toolbar and the typed
 * search text change at once. A resizing row is clipped to its moving box, so an opened row's card unfolds instead of
 * overlapping the rows below.
 */
export const LIST_VIEW_TRANSITION_CSS = `
::view-transition-old(root) {
    display: none;
}

::view-transition-new(root) {
    animation: none;
}

::view-transition-group(*) {
    animation-duration: 280ms;
    animation-timing-function: cubic-bezier(0.22, 1, 0.36, 1);
    overflow: clip;
}

::view-transition-old(*):only-child {
    animation: 120ms ease-out both connections-list-fade-out;
}

::view-transition-new(*):only-child {
    animation: 200ms 80ms ease-out both connections-list-fade-in;
}

@keyframes connections-list-fade-out {
    to {
        opacity: 0;
    }
}

@keyframes connections-list-fade-in {
    from {
        opacity: 0;
    }
}

@media (prefers-reduced-motion: reduce) {
    ::view-transition-group(*),
    ::view-transition-old(*),
    ::view-transition-new(*) {
        animation: none !important;
    }
}
`;
