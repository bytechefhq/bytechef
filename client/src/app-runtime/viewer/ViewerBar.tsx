import Badge from '@/components/Badge/Badge';
import Button from '@/components/Button/Button';
import {AppWindowIcon, MessageSquareIcon, MousePointerClickIcon, PlayIcon, SquareIcon} from 'lucide-react';

import {ChatButton} from './chat/ChatButton';

import type {Ref} from 'react';

export interface ChatViewI {
    buttonRef: Ref<HTMLButtonElement>;
    hasNewAnswer: boolean;
    isAppShown: boolean;
    isChatShown: boolean;
    isNarrow: boolean;
    onShowApp: () => void;
    onShowChat: () => void;
}

export interface SelectButtonI {
    buttonRef: Ref<HTMLButtonElement>;
    isPressed: boolean;
    onPress: () => void;
}

interface ViewerBarProps {
    appName?: string;
    chatView?: ChatViewI;
    environment?: string;
    isPreview?: boolean;
    isRunning: boolean;
    onStart?: () => void;
    onStop: () => void;
    ownerName?: string;
    selectButton?: SelectButtonI;
}

export const ViewerBar = ({
    appName,
    chatView,
    environment,
    isPreview,
    isRunning,
    onStart,
    onStop,
    ownerName,
    selectButton,
}: ViewerBarProps) => (
    <header className="flex min-h-10 shrink-0 flex-wrap items-center gap-x-2 gap-y-1 border-b border-stroke-neutral-secondary bg-surface-neutral-primary px-3 py-1 text-sm">
        <div className="flex min-w-0 flex-1 basis-60 items-center gap-2">
            <AppWindowIcon aria-hidden className="size-4 shrink-0 text-content-neutral-secondary" />

            <span className="shrink-0 text-content-neutral-secondary">ByteChef app</span>

            {appName && <strong className="truncate font-semibold">{appName}</strong>}

            {ownerName && <span className="truncate text-content-neutral-secondary">by {ownerName}</span>}

            {isPreview && <Badge label="Preview" styleType="primary-outline" />}

            {environment && <Badge label={toEnvironmentLabel(environment)} styleType="secondary-outline" />}
        </div>

        <div className="ml-auto flex shrink-0 items-center gap-2">
            {chatView && <ChatViewButtons chatView={chatView} />}

            {selectButton && (
                <Button
                    aria-pressed={selectButton.isPressed}
                    icon={<MousePointerClickIcon />}
                    label="Select"
                    onClick={selectButton.onPress}
                    onMouseDown={(event) => event.preventDefault()}
                    ref={selectButton.buttonRef}
                    size="sm"
                    variant={selectButton.isPressed ? 'secondary' : 'ghost'}
                />
            )}

            {isRunning && <Button icon={<SquareIcon />} label="Stop" onClick={onStop} size="sm" variant="ghost" />}

            {onStart && <Button icon={<PlayIcon />} label="Start again" onClick={onStart} size="sm" variant="ghost" />}
        </div>
    </header>
);

const ChatViewButtons = ({
    chatView: {buttonRef, hasNewAnswer, isAppShown, isChatShown, isNarrow, onShowApp, onShowChat},
}: {
    chatView: ChatViewI;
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
                onClick={onShowChat}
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
                onClick={onShowApp}
                size="sm"
                variant={isAppShown ? 'secondary' : 'ghost'}
            />

            <ChatButton
                aria-label={chatLabel}
                aria-pressed={isChatShown}
                onClick={onShowChat}
                ref={buttonRef}
                size="sm"
                variant={isChatShown ? 'secondary' : 'ghost'}
            >
                {chatContent}
            </ChatButton>
        </div>
    );
};

function toEnvironmentLabel(environment: string) {
    return `${environment.charAt(0).toUpperCase()}${environment.slice(1).toLowerCase()}`;
}
