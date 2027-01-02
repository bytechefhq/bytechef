export type ViewerButtonType = 'app' | 'chat' | 'reload' | 'select' | 'start' | 'stop';

export interface ChatButtonsStateI {
    hasNewAnswer: boolean;
    isAppShown: boolean;
    isChatShown: boolean;
    isNarrow: boolean;
}

export interface ViewerButtonsStateI {
    chat?: ChatButtonsStateI;
    isRunning: boolean;
    isSelectable: boolean;
    isSelecting: boolean;
    isStartable: boolean;
}

export const BUTTONS_STATE_MESSAGE = 'appViewerButtons';
export const FOCUS_BUTTON_MESSAGE = 'focusAppViewerButton';
export const PRESS_BUTTON_MESSAGE = 'pressAppViewerButton';
