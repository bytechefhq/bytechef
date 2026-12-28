import {
    FileError,
    formatFileSize,
    getBusyFileMessage,
    getFailedFileMessage,
    type TableFile,
    type TableFileUpload,
    uploadFile,
} from '@bytechef/app/files';
import {
    type ChangeEvent,
    type KeyboardEvent,
    type MouseEvent,
    type ReactNode,
    useEffect,
    useId,
    useLayoutEffect,
    useRef,
    useState,
} from 'react';

import {Button} from '@/components/ui/button';

export interface FileInputProps {
    column: string;
    disabled?: boolean;
    error?: ReactNode;
    hint?: ReactNode;
    label: ReactNode;
    onBusyChange?: (isBusy: boolean) => void;
    onChange: (value: TableFileUpload | null) => void;
    pictures?: boolean;
    required?: boolean;
    tableKey: string;
    value: TableFile | TableFileUpload | null;
}

interface UploadStateI {
    attemptCount: number;
    canRetry: boolean;
    file?: File;
    isStopped: boolean;
    message: string;
    needsSignIn: boolean;
    percent: number;
    state: 'failed' | 'free' | 'preparing' | 'sending';
}

const FREE_STATE: UploadStateI = {
    attemptCount: 0,
    canRetry: false,
    isStopped: false,
    message: '',
    needsSignIn: false,
    percent: 0,
    state: 'free',
};

const MAXIMUM_ATTEMPTS = 5;
const MAXIMUM_LABEL_LENGTH = 200;
const PICTURE_TYPES = ['image/jpeg', 'image/png', 'image/webp'];
const SERVICE_FAILED_MESSAGE = "Files can't be reached right now. Please try again later.";
const SIGN_IN_ADDRESS = '/auth/login?returnTo=/';

export function FileInput(props: FileInputProps) {
    return <FileInputField {...props} key={JSON.stringify([props.tableKey, props.column])} />;
}

function FileInputField({
    column,
    disabled = false,
    error,
    hint,
    label,
    onBusyChange,
    onChange,
    pictures = false,
    required = false,
    tableKey,
    value,
}: FileInputProps) {
    const [upload, setUpload] = useState(FREE_STATE);

    const cancelButtonRef = useRef<HTMLButtonElement>(null);
    const controllerRef = useRef<AbortController>(null);
    const groupRef = useRef<HTMLFieldSetElement>(null);
    const holdMessageRef = useRef<HTMLParagraphElement>(null);
    const inputRef = useRef<HTMLInputElement>(null);
    const onBusyChangeRef = useRef(onBusyChange);
    const onChangeRef = useRef(onChange);
    const ownValueRef = useRef<TableFileUpload | null>(undefined);
    const valueRef = useRef(value);

    const id = useId();

    const {attemptCount, canRetry, file, isStopped, message, needsSignIn, percent, state} = upload;

    const isBusy = state === 'preparing' || state === 'sending';
    const isPending = state !== 'free';
    const isTooLargeToShow = pictures && value && !value.isPicture && PICTURE_TYPES.includes(value.type);
    const labelText = toLabelText(label) || column;

    const holdMessage = isBusy ? getBusyFileMessage(labelText) : getFailedFileMessage(labelText, canRetry);

    const changeValue = (nextValue: TableFileUpload | null) => {
        ownValueRef.current = nextValue;

        onChangeRef.current(nextValue);
    };

    const focusField = () => {
        const isDisabled = inputRef.current?.hasAttribute('aria-disabled');

        const field = isDisabled ? groupRef.current : inputRef.current;

        field?.focus({preventScroll: true});
    };

    const endUpload = (nextUpload = FREE_STATE) => {
        controllerRef.current?.abort();

        if (cancelButtonRef.current && cancelButtonRef.current === document.activeElement) {
            focusField();
        }

        setUpload(nextUpload);
    };

    const sendFile = async (sentFile: File, nextAttemptCount: number) => {
        controllerRef.current?.abort();

        const controller = new AbortController();

        const {signal} = controller;

        controllerRef.current = controller;

        setUpload({...FREE_STATE, attemptCount: nextAttemptCount, file: sentFile, state: 'preparing'});

        const changeUpload = (nextUpload: Partial<UploadStateI>) => {
            if (!signal.aborted) {
                setUpload((previousUpload) => ({...previousUpload, ...nextUpload}));
            }
        };

        let uploadedFile: TableFileUpload;

        try {
            uploadedFile = await uploadFile({
                column,
                file: sentFile,
                onProgress: (nextState, nextPercent) => changeUpload({percent: nextPercent, state: nextState}),
                pictures,
                signal,
                tableKey,
            });
        } catch (reason) {
            const fileError =
                reason instanceof FileError ? reason : new FileError(SERVICE_FAILED_MESSAGE, {canRetry: true});

            changeUpload({
                canRetry: fileError.canRetry && nextAttemptCount < MAXIMUM_ATTEMPTS,
                message: fileError.message,
                needsSignIn: fileError.needsSignIn,
                state: 'failed',
            });

            return;
        }

        if (!signal.aborted) {
            endUpload();
            changeValue(uploadedFile);
        }
    };

    const sendChosenFile = (input: HTMLInputElement, isAccepted: boolean) => {
        const chosenFiles = [...(input.files ?? [])];

        const [chosenFile] = chosenFiles;

        input.value = '';

        if (isAccepted && chosenFile && chosenFiles.length === 1) {
            void sendFile(chosenFile, 0);
        }
    };

    const handleCancelClick = (event: MouseEvent) => {
        event.stopPropagation();

        endUpload();
        focusField();
    };

    const handleEnterKeyDown = (event: KeyboardEvent) => {
        if (event.key === 'Enter') {
            event.stopPropagation();
        }
    };

    const handleFileChange = (event: ChangeEvent<HTMLInputElement>) => {
        event.stopPropagation();

        sendChosenFile(event.currentTarget, !disabled);
    };

    const handleInputClick = (event: MouseEvent) => {
        event.stopPropagation();

        if (disabled) {
            event.preventDefault();
        }
    };

    const handleRemoveClick = (event: MouseEvent) => {
        event.stopPropagation();

        endUpload();
        focusField();
        changeValue(null);
    };

    const handleRetryClick = (event: MouseEvent) => {
        event.stopPropagation();

        if (file) {
            void sendFile(file, attemptCount + 1);
        }

        focusField();
    };

    const getBoxText = () => {
        if (state === 'preparing') {
            return 'Getting ready\u2026';
        }

        if (state === 'sending') {
            return `Uploading ${percent}%`;
        }

        if (value) {
            return 'Choose another file';
        }

        return pictures ? 'Choose a picture' : 'Choose a file';
    };

    const buttonProps = {
        'aria-describedby': `${id}legend`,
        onKeyDown: handleEnterKeyDown,
        size: 'sm',
        type: 'button',
        variant: 'secondary',
    } as const;

    useLayoutEffect(() => {
        onBusyChangeRef.current = onBusyChange;
        onChangeRef.current = onChange;
    });

    useLayoutEffect(() => {
        inputRef.current?.setCustomValidity(isPending ? holdMessage : '');
    }, [holdMessage, isPending]);

    useLayoutEffect(() => {
        const previousValue = valueRef.current;

        valueRef.current = value;

        if (isSameFile(value, previousValue)) {
            return;
        }

        const ownValue = ownValueRef.current;

        ownValueRef.current = undefined;

        if (isPending && (ownValue === undefined || !isSameFile(value, ownValue))) {
            endUpload({...FREE_STATE, file, isStopped: true});
        } else if (isStopped) {
            setUpload(FREE_STATE);
        }
    });

    useLayoutEffect(() => {
        const input = inputRef.current;

        if (!isPending || !input) {
            return;
        }

        const holdForm = (event: Event) => {
            const {submitter} = event as SubmitEvent;

            const submitMethod = submitter?.getAttribute('formmethod') ?? '';

            if (event.target !== input.form || submitMethod.toLowerCase() === 'dialog') {
                return;
            }

            event.preventDefault();
            event.stopImmediatePropagation();

            input.focus();

            if (document.activeElement !== input) {
                holdMessageRef.current?.focus();
            }
        };

        document.addEventListener('submit', holdForm, true);

        return () => document.removeEventListener('submit', holdForm, true);
    }, [isPending]);

    useEffect(() => {
        if (!isPending) {
            return;
        }

        onBusyChangeRef.current?.(true);

        return () => onBusyChangeRef.current?.(false);
    }, [isPending]);

    useEffect(() => {
        const input = inputRef.current;

        let isMounted = true;

        const stopEvent = (event: Event) => event.stopPropagation();

        input?.addEventListener('cancel', stopEvent);

        queueMicrotask(() => {
            if (isMounted && input) {
                sendChosenFile(input, !disabled && !valueRef.current);
            }
        });

        return () => {
            isMounted = false;

            input?.removeEventListener('cancel', stopEvent);

            controllerRef.current?.abort();

            setUpload(FREE_STATE);
        };
    }, []);

    return (
        <fieldset
            aria-describedby={isPending ? `${id}hold` : undefined}
            className="flex min-w-0 flex-col gap-2 text-sm wrap-anywhere"
            ref={groupRef}
            tabIndex={-1}
        >
            <legend className="mb-2 font-medium" id={`${id}legend`}>
                {label}
            </legend>

            <div className="relative">
                <input
                    accept={pictures ? PICTURE_TYPES.join(',') : undefined}
                    aria-describedby={['status', 'failure', 'hold', 'note', 'hint', 'error']
                        .map((part) => id + part)
                        .join(' ')}
                    aria-disabled={disabled || undefined}
                    aria-invalid={error ? true : undefined}
                    aria-labelledby={`${id}legend ${id}box`}
                    className="peer absolute inset-0 size-full cursor-pointer opacity-0 disabled:cursor-default aria-disabled:cursor-default"
                    disabled={disabled && !isPending}
                    onChange={handleFileChange}
                    onClick={handleInputClick}
                    onKeyDown={handleEnterKeyDown}
                    ref={inputRef}
                    required={required && !value}
                    type="file"
                />

                <div
                    aria-hidden="true"
                    className="flex min-h-11 items-center rounded-md border border-input bg-background px-3 py-2 shadow-xs peer-focus-visible:border-ring peer-focus-visible:ring-[3px] peer-focus-visible:ring-ring/50 peer-aria-disabled:opacity-50 peer-aria-invalid:border-destructive"
                    id={`${id}box`}
                >
                    {getBoxText()}
                </div>
            </div>

            <p aria-live="polite" className="text-muted-foreground" id={`${id}status`} role="status">
                {isBusy && 'Uploading '}

                {(isBusy || value) && <span dir="auto">{isBusy ? file?.name : value?.name}</span>}

                {!isBusy && value && `, ${formatFileSize(value.size)}`}

                {isStopped && (
                    <span className="block">
                        The upload of &quot;<span dir="auto">{file?.name}</span>&quot; was stopped because the form
                        changed. Choose the file again if you still need it.
                    </span>
                )}
            </p>

            {state === 'failed' && (
                <p className="text-destructive" id={`${id}failure`} role="alert">
                    {message}
                </p>
            )}

            {isPending && (
                <p id={`${id}hold`} ref={holdMessageRef} tabIndex={-1}>
                    {holdMessage}
                </p>
            )}

            {(isPending || value) && (
                <div className="flex flex-wrap gap-2">
                    {needsSignIn && (
                        <Button {...buttonProps} asChild onClick={(event) => event.stopPropagation()} type={undefined}>
                            <a href={SIGN_IN_ADDRESS} rel="noopener" target="_blank">
                                Sign in
                            </a>
                        </Button>
                    )}

                    {canRetry && (
                        <Button {...buttonProps} onClick={handleRetryClick}>
                            Try again
                        </Button>
                    )}

                    {isPending && (
                        <Button {...buttonProps} onClick={handleCancelClick} ref={cancelButtonRef}>
                            Cancel
                        </Button>
                    )}

                    {value && (
                        <Button {...buttonProps} disabled={disabled && !isPending} onClick={handleRemoveClick}>
                            Remove
                        </Button>
                    )}
                </div>
            )}

            {isTooLargeToShow && (
                <p id={`${id}note`}>This picture is too large to be shown. It can only be saved as a file.</p>
            )}

            {hint && (
                <p className="text-muted-foreground" id={`${id}hint`}>
                    {hint}
                </p>
            )}

            {error && (
                <p className="text-destructive" id={`${id}error`} role="alert">
                    {error}
                </p>
            )}
        </fieldset>
    );
}

function getUploadId(file: TableFile | TableFileUpload) {
    return 'uploadId' in file ? file.uploadId : undefined;
}

function isSameFile(first: FileInputProps['value'], second: FileInputProps['value']) {
    if (!first || !second) {
        return !first === !second;
    }

    const firstUploadId = getUploadId(first);
    const secondUploadId = getUploadId(second);

    if (firstUploadId && secondUploadId) {
        return firstUploadId === secondUploadId;
    }

    if (firstUploadId || secondUploadId) {
        return first.name === second.name && first.size === second.size && first.type === second.type;
    }

    return 'id' in first && 'id' in second && String(first.id) === String(second.id);
}

function toLabelText(label: ReactNode) {
    if (typeof label !== 'number' && typeof label !== 'string') {
        return '';
    }

    const words = String(label).split(/\s+/).filter(Boolean);

    const text = words.join(' ').slice(0, MAXIMUM_LABEL_LENGTH);

    return text.replace(/[\ud800-\udbff]$/, '');
}
