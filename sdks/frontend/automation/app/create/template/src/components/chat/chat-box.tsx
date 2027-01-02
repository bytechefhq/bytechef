import {ACCEPTED_FILES, type AddedFileI} from '@bytechef/app/chat';
import {ArrowUpIcon, PaperclipIcon, SquareIcon} from 'lucide-react';
import {type ChangeEvent, type KeyboardEvent, useRef} from 'react';

import {Button} from '@/components/ui/button';

import {AddedFiles} from './chat-files';

interface ChatBoxProps {
    fileError?: string;
    files: AddedFileI[];
    isDisabled: boolean;
    isSending: boolean;
    isWaiting: boolean;
    isWorking: boolean;
    onAddFiles: (files: File[]) => void;
    onChange: (text: string) => void;
    onRemoveFile: (key: number) => void;
    onSend: () => void;
    onStop: () => void;
    takesFiles: boolean;
    text: string;
}

const INPUT_METHOD_KEY_CODE = 229;
const READERS_TEXT = "People who can see this project's executions can read these messages and files.";

export function ChatBox({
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
    takesFiles,
    text,
}: ChatBoxProps) {
    const attachButtonRef = useRef<HTMLButtonElement>(null);
    const fileInputRef = useRef<HTMLInputElement>(null);

    const isSendDisabled =
        isDisabled || text.trim() === '' || files.some(({error, storedFile}) => error || !storedFile);

    const readyFileCount = files.filter(({error, storedFile}) => !error && storedFile).length;

    const addChosenFiles = ({target}: ChangeEvent<HTMLInputElement>) => {
        onAddFiles([...(target.files ?? [])]);

        target.value = '';
    };

    const removeFile = (key: number) => {
        onRemoveFile(key);

        attachButtonRef.current?.focus();
    };

    const sendWithEnter = (event: KeyboardEvent) => {
        const {key, keyCode, nativeEvent, repeat, shiftKey} = event;

        if (key !== 'Enter' || shiftKey || nativeEvent.isComposing || keyCode === INPUT_METHOD_KEY_CODE) {
            return;
        }

        event.preventDefault();

        if (!repeat && !isWorking && !isSendDisabled) {
            onSend();
        }
    };

    return (
        <div className="mx-auto w-full max-w-3xl shrink-0 px-4 pb-3">
            <div className="flex flex-col gap-1 rounded-lg border p-2 focus-within:ring-2 focus-within:ring-ring">
                <textarea
                    aria-label="Message"
                    className="field-sizing-content max-h-40 min-h-10 w-full resize-none bg-transparent px-1 text-base outline-none md:text-sm"
                    onChange={({target}) => onChange(target.value)}
                    onKeyDown={sendWithEnter}
                    placeholder={isWaiting ? 'The agent waits for the answer above' : 'Write a message'}
                    readOnly={isWaiting}
                    rows={2}
                    value={text}
                />

                {files.length > 0 && <AddedFiles files={files} isDisabled={isSending} onRemove={removeFile} />}

                <span aria-live="polite" className="sr-only">
                    {readyFileCount > 0 ? `Files added: ${readyFileCount}` : ''}
                </span>

                {fileError && (
                    <p className="px-1 text-xs text-destructive" role="alert">
                        {fileError}
                    </p>
                )}

                <div className="flex justify-between">
                    {takesFiles && (
                        <>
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

                            <Button
                                aria-label="Attach files"
                                disabled={isDisabled || isWaiting}
                                onClick={() => fileInputRef.current?.click()}
                                ref={attachButtonRef}
                                size="icon-sm"
                                title="Attach files"
                                type="button"
                                variant="ghost"
                            >
                                <PaperclipIcon aria-hidden />
                            </Button>
                        </>
                    )}

                    {isWorking ? (
                        <Button className="ml-auto" onClick={onStop} size="sm" type="button" variant="outline">
                            <SquareIcon aria-hidden />
                            Stop answer
                        </Button>
                    ) : (
                        <Button className="ml-auto" disabled={isSendDisabled} onClick={onSend} size="sm" type="button">
                            <ArrowUpIcon aria-hidden />
                            Send
                        </Button>
                    )}
                </div>
            </div>

            <p className="pt-2 text-xs text-muted-foreground">{READERS_TEXT}</p>
        </div>
    );
}
