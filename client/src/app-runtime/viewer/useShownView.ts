import {useCallback, useState, useSyncExternalStore} from 'react';

import type {ChatSideType} from '../shared/chatRequest';

export type ShownViewType = 'app' | 'both' | 'chat';

const NARROW_WINDOW_QUERY = '(max-width: 767px)';

interface ChosenViewI {
    side?: ChatSideType;
    view?: 'app' | 'chat';
}

export function useShownView(side: ChatSideType | undefined) {
    const isNarrow = useSyncExternalStore(followWindow, isWindowNarrow);

    const [chosenView, setChosenView] = useState<ChosenViewI>({side});

    if (chosenView.side !== side) {
        setChosenView({side});
    }

    const isBothShown = side === undefined || (side === 'left' && !isNarrow);
    const firstView = side === 'full' ? 'chat' : 'app';

    const shownView: ShownViewType = isBothShown ? 'both' : (chosenView.view ?? firstView);

    const switchView = useCallback(
        () => setChosenView({side, view: shownView === 'chat' ? 'app' : 'chat'}),
        [shownView, side]
    );

    return {shownView, switchView};
}

function followWindow(onChange: () => void) {
    const mediaQueryList = window.matchMedia(NARROW_WINDOW_QUERY);

    mediaQueryList.addEventListener('change', onChange);

    return () => mediaQueryList.removeEventListener('change', onChange);
}

function isWindowNarrow() {
    return window.matchMedia(NARROW_WINDOW_QUERY).matches;
}
