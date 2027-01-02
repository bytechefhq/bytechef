import {MessageSquareIcon, MousePointerClickIcon, PlayIcon, SquareIcon} from 'lucide-react';

import {TooltipIconButton} from './TooltipIconButton';
import {ChatButton} from './chat/ChatButton';

import type {Ref} from 'react';

import type {ChatButtonsStateI, ViewerButtonType, ViewerButtonsStateI} from './buttonMessages';

export interface ViewerButtonsProps {
    chatButtonRef?: Ref<HTMLButtonElement>;
    onPress: (button: ViewerButtonType) => void;
    selectButtonRef?: Ref<HTMLButtonElement>;
    state: ViewerButtonsStateI;
}

export const ViewerButtons = ({
    chatButtonRef,
    onPress,
    selectButtonRef,
    state: {chat, isRunning, isSelectable, isSelecting, isStartable},
}: ViewerButtonsProps) => (
    <>
        {chat && <ChatViewButtons buttonRef={chatButtonRef} chat={chat} onPress={onPress} />}

        {isSelectable && (
            <TooltipIconButton
                aria-pressed={isSelecting}
                className={
                    isSelecting
                        ? 'bg-surface-brand-secondary text-content-brand-primary hover:bg-surface-brand-secondary-hover hover:text-content-brand-primary dark:hover:bg-surface-brand-secondary-hover'
                        : undefined
                }
                icon={<MousePointerClickIcon />}
                label="Select"
                onClick={() => onPress('select')}
                onMouseDown={(event) => event.preventDefault()}
                ref={selectButtonRef}
                tooltip={isSelecting ? 'Stop selecting' : 'Select a part to change'}
            />
        )}

        {isRunning && <TooltipIconButton icon={<SquareIcon />} label="Stop" onClick={() => onPress('stop')} />}

        {isStartable && <TooltipIconButton icon={<PlayIcon />} label="Start again" onClick={() => onPress('start')} />}
    </>
);

const ChatViewButtons = ({
    buttonRef,
    chat: {hasNewAnswer, isAppShown, isChatShown, isNarrow},
    onPress,
}: {
    buttonRef?: Ref<HTMLButtonElement>;
    chat: ChatButtonsStateI;
    onPress: (button: ViewerButtonType) => void;
}) => {
    const chatLabel = hasNewAnswer ? 'Chat, new answer' : 'Chat';

    const chatContent = (
        <>
            Chat
            {hasNewAnswer && <span aria-hidden className="size-2 rounded-full bg-surface-brand-primary" />}
        </>
    );

    if (!isNarrow) {
        return isChatShown ? null : (
            <ChatButton
                aria-label={chatLabel}
                icon={<MessageSquareIcon />}
                onClick={() => onPress('chat')}
                ref={buttonRef}
                size="sm"
                variant="outline"
            >
                {chatContent}
            </ChatButton>
        );
    }

    return (
        <div aria-label="Shown part" className="flex gap-1" role="group">
            <ChatButton
                aria-pressed={isAppShown}
                label="App"
                onClick={() => onPress('app')}
                size="sm"
                variant={isAppShown ? 'secondary' : 'ghost'}
            />

            <ChatButton
                aria-label={chatLabel}
                aria-pressed={isChatShown}
                onClick={() => onPress('chat')}
                ref={buttonRef}
                size="sm"
                variant={isChatShown ? 'secondary' : 'ghost'}
            >
                {chatContent}
            </ChatButton>
        </div>
    );
};
