import {ViewerButtons} from '@/app-runtime/viewer/ViewerButtons';
import {PRESS_BUTTON_MESSAGE, type ViewerButtonType} from '@/app-runtime/viewer/buttonMessages';
import {EarlyInputGuardContext} from '@/app-runtime/viewer/chat/earlyInputGuardContext';
import {useEarlyInputGuard} from '@/app-runtime/viewer/useEarlyInputGuard';
import {type AppViewerButtonsI} from '@/ee/pages/automation/ai-hub/resources/useAppViewerButtons';
import {type RefObject, useEffect, useLayoutEffect, useRef} from 'react';

interface AiHubAppViewerButtonsProps {
    buttons: AppViewerButtonsI;
    frameRef: RefObject<HTMLIFrameElement | null>;
    instanceId: string;
}

const AiHubAppViewerButtons = ({buttons: {focusedButton, state}, frameRef, instanceId}: AiHubAppViewerButtonsProps) => {
    const chatButtonRef = useRef<HTMLButtonElement>(null);
    const selectButtonRef = useRef<HTMLButtonElement>(null);

    const earlyInputGuard = useEarlyInputGuard();

    const {restart: restartGuard} = earlyInputGuard;

    const chatShown = state.chat?.isChatShown;
    const chatNarrow = state.chat?.isNarrow;

    const handlePress = (button: ViewerButtonType) => {
        const frameWindow = frameRef.current?.contentWindow;

        if (button === 'chat' || (button === 'select' && !state.isSelecting)) {
            frameWindow?.focus();
        }

        frameWindow?.postMessage({button, instanceId, kind: PRESS_BUTTON_MESSAGE}, window.location.origin);
    };

    useLayoutEffect(() => {
        restartGuard();
    }, [chatNarrow, chatShown, restartGuard, state.isRunning]);

    useEffect(() => {
        if (!focusedButton || document.activeElement !== frameRef.current) {
            return;
        }

        if (focusedButton.button === 'chat') {
            chatButtonRef.current?.focus();
        } else if (focusedButton.button === 'select') {
            selectButtonRef.current?.focus();
        }
    }, [focusedButton, frameRef]);

    return (
        <EarlyInputGuardContext.Provider value={earlyInputGuard}>
            <ViewerButtons
                chatButtonRef={chatButtonRef}
                onPress={handlePress}
                selectButtonRef={selectButtonRef}
                state={state}
            />
        </EarlyInputGuardContext.Provider>
    );
};

export default AiHubAppViewerButtons;
