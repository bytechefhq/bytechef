import {
    BUTTONS_STATE_MESSAGE,
    FOCUS_BUTTON_MESSAGE,
    type ViewerButtonType,
    type ViewerButtonsStateI,
} from '@/app-runtime/viewer/buttonMessages';
import {type RefObject, useEffect, useRef} from 'react';

export interface AppViewerButtonsI {
    focusedButton?: {button: ViewerButtonType};
    state: ViewerButtonsStateI;
}

interface UseAppViewerButtonsProps {
    frameKey: string;
    frameRef: RefObject<HTMLIFrameElement | null>;
    instanceId: string;
    onButtonsChange: (buttons: AppViewerButtonsI | undefined) => void;
}

const useAppViewerButtons = ({frameKey, frameRef, instanceId, onButtonsChange}: UseAppViewerButtonsProps) => {
    const buttonsRef = useRef<AppViewerButtonsI | undefined>(undefined);

    useEffect(() => {
        const handleMessage = ({data, origin, source}: MessageEvent) => {
            if (origin !== window.location.origin || !source || source !== frameRef.current?.contentWindow) {
                return;
            }

            if (data?.instanceId !== instanceId) {
                return;
            }

            if (data.kind === BUTTONS_STATE_MESSAGE) {
                buttonsRef.current = {...buttonsRef.current, state: data.state};
            } else if (data.kind === FOCUS_BUTTON_MESSAGE && buttonsRef.current) {
                buttonsRef.current = {...buttonsRef.current, focusedButton: {button: data.button}};
            } else {
                return;
            }

            onButtonsChange(buttonsRef.current);
        };

        window.addEventListener('message', handleMessage);

        return () => {
            window.removeEventListener('message', handleMessage);

            buttonsRef.current = undefined;

            onButtonsChange(undefined);
        };
    }, [frameKey, frameRef, instanceId, onButtonsChange]);
};

export default useAppViewerButtons;
