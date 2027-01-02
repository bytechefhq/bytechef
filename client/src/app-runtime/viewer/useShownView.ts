import {useCallback, useState, useSyncExternalStore} from 'react';

import type {ChatRequestI} from '../shared/chatRequest';

export type ShownViewType = 'app' | 'both' | 'chat';

const NARROW_WINDOW_QUERY = '(max-width: 767px)';

const NO_CHOICES: ChoicesI = {};

type ChosenViewType = 'app' | 'chat';

interface ChoicesI {
    openingCount?: number;
    page?: ChosenViewType;
    panel?: ChosenViewType;
}

export function useShownView(chatRequest: ChatRequestI | undefined) {
    const isNarrow = useSyncExternalStore(followWindow, isWindowNarrow);

    const [choices, setChoices] = useState(NO_CHOICES);

    const openingCount = chatRequest?.opening?.count;
    const place = chatRequest?.side === 'full' ? 'page' : 'panel';

    if (openingCount !== undefined && openingCount !== choices.openingCount) {
        setChoices({...choices, openingCount, [place]: 'chat'});
    }

    const chooseView = useCallback(
        (view: ChosenViewType) => setChoices((currentChoices) => ({...currentChoices, [place]: view})),
        [place]
    );

    const forgetChoices = useCallback(() => setChoices(NO_CHOICES), []);

    const view = choices[place] ?? (isNarrow && place === 'panel' ? 'app' : 'chat');

    const chatView: ShownViewType = place === 'panel' && !isNarrow ? 'both' : 'chat';

    return {chooseView, forgetChoices, isNarrow, shownView: chatRequest && view === 'chat' ? chatView : 'app'};
}

function followWindow(onChange: () => void) {
    const mediaQueryList = window.matchMedia(NARROW_WINDOW_QUERY);

    mediaQueryList.addEventListener('change', onChange);

    return () => mediaQueryList.removeEventListener('change', onChange);
}

function isWindowNarrow() {
    return window.matchMedia(NARROW_WINDOW_QUERY).matches;
}
