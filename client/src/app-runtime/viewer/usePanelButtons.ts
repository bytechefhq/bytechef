import {useEffect, useLayoutEffect} from 'react';

import {
    BUTTONS_STATE_MESSAGE,
    FOCUS_BUTTON_MESSAGE,
    PRESS_BUTTON_MESSAGE,
    type ViewerButtonType,
    type ViewerButtonsStateI,
} from './buttonMessages';

interface UsePanelButtonsProps {
    instanceId: string;
    isInPanel: boolean;
    onPress: (button: ViewerButtonType) => void;
    state: ViewerButtonsStateI;
}

export function focusPanelButton(instanceId: string, button: ViewerButtonType) {
    window.parent.postMessage({button, instanceId, kind: FOCUS_BUTTON_MESSAGE}, window.location.origin);
}

export function usePanelButtons({instanceId, isInPanel, onPress, state}: UsePanelButtonsProps) {
    const stateText = JSON.stringify(state);

    useLayoutEffect(() => {
        if (isInPanel) {
            window.parent.postMessage(
                {instanceId, kind: BUTTONS_STATE_MESSAGE, state: JSON.parse(stateText)},
                window.location.origin
            );
        }
    }, [instanceId, isInPanel, stateText]);

    useEffect(() => {
        if (!isInPanel) {
            return;
        }

        const receivePress = ({data, origin, source}: MessageEvent) => {
            if (
                origin === window.location.origin &&
                source === window.parent &&
                data?.kind === PRESS_BUTTON_MESSAGE &&
                data.instanceId === instanceId
            ) {
                onPress(data.button);
            }
        };

        window.addEventListener('message', receivePress);

        return () => window.removeEventListener('message', receivePress);
    }, [instanceId, isInPanel, onPress]);
}
