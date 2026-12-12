import {flushSync} from 'react-dom';

export const LIST_ROW_DATA_ATTRIBUTE = 'data-list2-row';

const LIST_ROW_SELECTOR = `[${LIST_ROW_DATA_ATTRIBUTE}]`;

const MAX_ANIMATED_ROW_COUNT = 60;

export const shouldAnimateList = (maxRowCount?: number) =>
    typeof document !== 'undefined' &&
    typeof document.startViewTransition === 'function' &&
    (maxRowCount ?? document.querySelectorAll(LIST_ROW_SELECTOR).length) <= MAX_ANIMATED_ROW_COUNT;

export const runListViewTransition = (update: () => void, maxRowCount?: number) => {
    if (!shouldAnimateList(maxRowCount)) {
        update();

        return;
    }

    document.startViewTransition(() => {
        flushSync(update);
    });
};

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
