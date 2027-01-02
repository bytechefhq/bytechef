import {ArrowUpIcon, PaperclipIcon, SquareIcon} from 'lucide-react';
import {type ChangeEvent, type KeyboardEvent, useContext, useRef} from 'react';

import {ACCEPTED_FILES} from '../../shared/chatFiles';
import {ChatButton} from './ChatButton';
import {AddedFiles} from './ChatFileList';
import {EarlyInputGuardContext} from './earlyInputGuardContext';

import type {AddedFileI} from '../../shared/chat/addedFiles';

export interface ChatDraftI {
    isEdited?: boolean;
    isSuggestion?: boolean;
    text: string;
}

interface ChatBoxProps {
    draft: ChatDraftI;
    fileError?: string;
    files: AddedFileI[];
    isDisabled: boolean;
    isSending: boolean;
    isWaiting: boolean;
    isWorking: boolean;
    onAddFiles: (files: File[]) => void;
    onChange: (draft: ChatDraftI) => void;
    onRemoveFile: (file: AddedFileI) => void;
    onSend: () => void;
    onStop: () => void;
}

const INPUT_METHOD_KEY_CODE = 229;
const WAITING_BOX_TEXT = 'The agent waits for the answer above';
const READERS_TEXT = "People who can see this project's executions can read these messages and files.";

export const ChatBox = ({
    draft,
    fileError,
    files,
    isDisabled,
    isSending,
    isWaiting,
    isWorking,
    onAddFiles,
    onChange,
    onRemoveFile,
    onSend,
    onStop,
}: ChatBoxProps) => {
    const guard = useContext(EarlyInputGuardContext);

    const attachButtonRef = useRef<HTMLButtonElement>(null);
    const fileInputRef = useRef<HTMLInputElement>(null);

    const isSendDisabled =
        isDisabled || draft.text.trim() === '' || files.some(({error, storedFile}) => error || !storedFile);

    const addedFileCount = files.filter(({error, storedFile}) => !error && storedFile).length;

    const removeFile = (file: AddedFileI) => {
        onRemoveFile(file);

        attachButtonRef.current?.focus();
    };

    const addChosenFiles = ({target}: ChangeEvent<HTMLInputElement>) => {
        onAddFiles([...(target.files ?? [])]);

        target.value = '';
    };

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
                    className="field-sizing-content max-h-40 min-h-10 w-full resize-none border-0 bg-transparent px-1 text-sm outline-none read-only:cursor-default focus:ring-0"
                    onChange={({target}) =>
                        onChange({
                            isEdited: true,
                            isSuggestion: draft.isSuggestion && target.value !== '',
                            text: target.value,
                        })
                    }
                    onKeyDown={sendWithEnter}
                    placeholder={isWaiting ? WAITING_BOX_TEXT : 'Write a message'}
                    readOnly={isWaiting}
                    rows={draft.isSuggestion ? 6 : 2}
                    value={draft.text}
                />

                {files.length > 0 && <AddedFiles files={files} isDisabled={isSending} onRemove={removeFile} />}

                <span aria-live="polite" className="sr-only">
                    {addedFileCount > 0 ? `Files added: ${addedFileCount}` : ''}
                </span>

                {fileError && (
                    <p className="px-1 text-xs text-content-destructive-primary" role="alert">
                        {fileError}
                    </p>
                )}

                <input
                    accept={ACCEPTED_FILES}
                    aria-hidden
                    className="hidden"
                    multiple
                    onChange={addChosenFiles}
                    ref={fileInputRef}
                    tabIndex={-1}
                    type="file"
                />

                <div className="flex justify-between">
                    <ChatButton
                        aria-label="Attach files"
                        disabled={isDisabled || isWaiting}
                        icon={<PaperclipIcon />}
                        onClick={() => fileInputRef.current?.click()}
                        ref={attachButtonRef}
                        size="iconSm"
                        title="Attach files"
                        variant="ghost"
                    />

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
