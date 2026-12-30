import {useCallback, useState, useSyncExternalStore} from 'react';

import {MAXIMUM_CHAT_WIDTH, MINIMUM_CHAT_WIDTH, isChatWidth} from '../shared/chatRequest';

const MINIMUM_PIXELS = 280;
const PREFIX = 'bytechef.appChatWidth.';

export function useChatWidth(instanceId: string, userId: number | string | undefined, requestedWidth: number) {
    const name = `${PREFIX}${JSON.stringify([instanceId, String(userId)])}`;

    const [ownWidth, setOwnWidth] = useState<{name: string; width?: number}>({name: ''});

    if (userId !== undefined && ownWidth.name !== name) {
        setOwnWidth({name, width: readWidth(name)});
    }

    const windowWidth = useSyncExternalStore(followWindow, getWindowWidth);

    const minimumWidth = Math.min(
        MAXIMUM_CHAT_WIDTH,
        Math.max(MINIMUM_CHAT_WIDTH, Math.ceil((MINIMUM_PIXELS / windowWidth) * 100))
    );

    const changeWidth = useCallback(
        (width: number) => {
            const newWidth = Math.min(MAXIMUM_CHAT_WIDTH, Math.max(minimumWidth, Math.round(width)));

            setOwnWidth({name, width: newWidth});

            storeWidth(name, newWidth);
        },
        [minimumWidth, name]
    );

    return {changeWidth, minimumWidth, width: Math.max(minimumWidth, ownWidth.width ?? requestedWidth)};
}

function followWindow(onChange: () => void) {
    window.addEventListener('resize', onChange);

    return () => window.removeEventListener('resize', onChange);
}

function getWindowWidth() {
    return window.innerWidth;
}

function readWidth(name: string) {
    try {
        const width = Number(window.localStorage.getItem(name) ?? '');

        return isChatWidth(width) ? width : undefined;
    } catch {
        return undefined;
    }
}

function storeWidth(name: string, width: number) {
    try {
        window.localStorage.setItem(name, String(width));
    } catch {
        return;
    }
}
