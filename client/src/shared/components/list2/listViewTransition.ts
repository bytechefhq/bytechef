import {flushSync} from 'react-dom';

/** Every row of a redesigned list carries this attribute, so the list can count its rows before it animates them. */
export const LIST_ROW_DATA_ATTRIBUTE = 'data-list2-row';

const LIST_ROW_SELECTOR = `[${LIST_ROW_DATA_ATTRIBUTE}]`;

// Every row is captured as its own snapshot. Up to this many rows that is cheap; past it a change is shown at once.
const MAX_ANIMATED_ROW_COUNT = 60;

/**
 * Whether a change to the list should animate: the browser supports same-document view transitions and the list is
 * small enough to snapshot every row, both before and after the change. A change that can show more rows than are on
 * screen passes the most rows it can show; otherwise the rows on screen are counted.
 */
export const shouldAnimateList = (maxRowCount?: number) =>
    typeof document !== 'undefined' &&
    typeof document.startViewTransition === 'function' &&
    (maxRowCount ?? document.querySelectorAll(LIST_ROW_SELECTOR).length) <= MAX_ANIMATED_ROW_COUNT;

/** Applies a state change inside a view transition, so each row glides to its new place. */
export const runListViewTransition = (update: () => void, maxRowCount?: number) => {
    if (!shouldAnimateList(maxRowCount)) {
        update();

        return;
    }

    document.startViewTransition(() => {
        flushSync(update);
    });
};

/** The list motion, mounted only while the page is: rows that stay move, rows that leave fade out, new rows fade in. */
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
    animation: 120ms ease-out both list2-fade-out;
}

::view-transition-new(*):only-child {
    animation: 200ms 80ms ease-out both list2-fade-in;
}

@keyframes list2-fade-out {
    to {
        opacity: 0;
    }
}

@keyframes list2-fade-in {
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
