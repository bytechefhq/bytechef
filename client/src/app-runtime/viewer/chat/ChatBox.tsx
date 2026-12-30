import {ArrowUpIcon, SquareIcon} from 'lucide-react';
import {type KeyboardEvent, useContext} from 'react';

import {ChatButton} from './ChatButton';
import {EarlyInputGuardContext} from './earlyInputGuardContext';

export interface ChatDraftI {
    isEdited?: boolean;
    isSuggestion?: boolean;
    text: string;
}

interface ChatBoxProps {
    draft: ChatDraftI;
    isDisabled: boolean;
    isWorking: boolean;
    onChange: (draft: ChatDraftI) => void;
    onSend: () => void;
    onStop: () => void;
}

const INPUT_METHOD_KEY_CODE = 229;
const READERS_TEXT = "People who can see this project's executions can read these messages.";

export const ChatBox = ({draft, isDisabled, isWorking, onChange, onSend, onStop}: ChatBoxProps) => {
    const guard = useContext(EarlyInputGuardContext);

    const isSendDisabled = isDisabled || draft.text.trim() === '';

    const sendWithEnter = (event: KeyboardEvent) => {
        const {key, keyCode, nativeEvent, repeat, shiftKey} = event;

        if (key !== 'Enter' || shiftKey || nativeEvent.isComposing || keyCode === INPUT_METHOD_KEY_CODE) {
            return;
        }

        event.preventDefault();

        if (!repeat && !isWorking && !isSendDisabled && guard && !guard.refuseEarlyInput(event)) {
            onSend();
        }
    };

    return (
        <div className="mx-auto w-full max-w-3xl shrink-0 px-4 pb-3">
            <div className="flex flex-col gap-1 rounded-lg border border-stroke-neutral-secondary p-2 focus-within:ring-2 focus-within:ring-stroke-brand-focus">
                {draft.isSuggestion && (
                    <span className="px-1 text-xs text-content-neutral-secondary" id="chat-suggestion">
                        Suggestion
                    </span>
                )}

                <textarea
                    aria-describedby={draft.isSuggestion ? 'chat-suggestion' : undefined}
                    aria-label="Message"
                    className="field-sizing-content max-h-40 min-h-10 w-full resize-none border-0 bg-transparent px-1 text-sm outline-none focus:ring-0"
                    onChange={({target}) =>
                        onChange({
                            isEdited: true,
                            isSuggestion: draft.isSuggestion && target.value !== '',
                            text: target.value,
                        })
                    }
                    onKeyDown={sendWithEnter}
                    placeholder="Write a message"
                    rows={draft.isSuggestion ? 6 : 2}
                    value={draft.text}
                />

                <div className="flex justify-end">
                    {isWorking ? (
                        <ChatButton
                            icon={<SquareIcon />}
                            label="Stop answer"
                            onClick={onStop}
                            size="sm"
                            variant="outline"
                        />
                    ) : (
                        <ChatButton
                            disabled={isSendDisabled}
                            icon={<ArrowUpIcon />}
                            label="Send"
                            onClick={onSend}
                            size="sm"
                        />
                    )}
                </div>
            </div>

            <p className="pt-2 text-xs text-content-neutral-secondary">{READERS_TEXT}</p>
        </div>
    );
};
