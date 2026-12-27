import {
    type KeyboardEvent,
    type MouseEvent,
    type ReactNode,
    createElement,
    useEffect,
    useId,
    useInsertionEffect,
    useRef,
    useState,
} from 'react';

import {getBusyFileMessage, getFailedFileMessage} from '../shared/fileMessages';
import {Button} from './components';
import {cutText} from './cutText';
import {
    type FileFieldRegistrationI,
    type FileFieldStateType,
    type FileValueI,
    formatFileSize,
    isFileValue,
    registerFileField,
} from './files';
import {joinSpaces} from './links';

import type {FileEventDetailType, FileFieldDescriptionI, UploadedFileI} from './protocol';

export interface FileInputProps {
    column: string;
    disabled?: boolean;
    error?: ReactNode;
    hint?: ReactNode;
    label: ReactNode;
    onChange: (value: UploadedFileI | null) => void;
    pictures?: boolean;
    required?: boolean;
    tableKey: string;
    value: FileValueI | UploadedFileI | null;
}

interface UploadStateI {
    canRetry: boolean;
    message: string;
    name: string;
    state: FileFieldStateType;
}

const BREAKING_STYLE = {overflowWrap: 'anywhere'} as const;
const FREE_STATE: UploadStateI = {canRetry: false, message: '', name: '', state: 'free'};
const MAXIMUM_LABEL_LENGTH = 200;
const NOT_SHOWN_MESSAGE = 'This picture is too large to be shown. It can only be saved as a file.';
const SHOWN_PICTURE_TYPES = ['image/jpeg', 'image/png', 'image/webp'];

export const FileInput = (props: FileInputProps) => (
    <FileInputField {...props} key={JSON.stringify([props.tableKey, props.column])} />
);

const FileInputField = ({
    column,
    disabled,
    error,
    hint,
    label,
    onChange,
    pictures,
    required,
    tableKey,
    value,
}: FileInputProps) => {
    const [attempt, setAttempt] = useState(0);
    const [canceled, setCanceled] = useState(0);
    const [upload, setUpload] = useState(FREE_STATE);

    const canRetryRef = useRef(false);
    const choiceRef = useRef(0);
    const fieldRef = useRef<HTMLElement>(null);
    const isCancelFocusedRef = useRef(false);
    const registrationRef = useRef<FileFieldRegistrationI>(null);
    const stateRef = useRef<FileFieldStateType>('free');

    const id = useId();

    const {canRetry, message, name, state} = upload;

    const file = isFileValue(value) ? value : undefined;
    const isBusy = state === 'busy';
    const isPending = state !== 'free';
    const labelText = toLabelText(label, column);

    const isTooLargeToShow = pictures && file && !file.isPicture && SHOWN_PICTURE_TYPES.includes(file.type);

    const description: FileFieldDescriptionI = {
        attempt,
        canceled,
        column,
        descriptionIds: ['status', 'failure', 'hold', 'note', 'hint', 'error'].map((part) => id + part).join(' '),
        hasValue: Boolean(file),
        isDisabled: Boolean(disabled),
        isInvalid: Boolean(error),
        isPictures: Boolean(pictures),
        labelId: `${id}legend`,
        labelText,
        required: Boolean(required),
        tableKey,
    };

    const changeUpload = (nextUpload: UploadStateI) => {
        canRetryRef.current = nextUpload.canRetry;
        stateRef.current = nextUpload.state;

        registrationRef.current?.setState(nextUpload.state, nextUpload.canRetry);

        setUpload(nextUpload);
    };

    const endUpload = () => {
        isCancelFocusedRef.current = false;

        changeUpload(FREE_STATE);
        setCanceled(choiceRef.current);

        fieldRef.current?.focus();
    };

    const handleCancelClick = (event: MouseEvent) => {
        event.stopPropagation();

        endUpload();
    };

    const handleEnterKeyDown = (event: KeyboardEvent) => {
        if (event.key === 'Enter') {
            event.stopPropagation();
        }
    };

    const handleFile = (event: {detail: FileEventDetailType; stopPropagation: () => void}) => {
        event.stopPropagation();

        const {detail} = event;

        if (detail.state === 'preparing') {
            choiceRef.current = detail.choice;

            changeUpload({...FREE_STATE, name: detail.name, state: 'busy'});
        } else if (detail.state === 'canceled') {
            changeUpload(FREE_STATE);
        } else if (stateRef.current === 'busy' && detail.state === 'failed') {
            changeUpload({...upload, canRetry: detail.canRetry, message: detail.message, state: 'failed'});
        } else if (stateRef.current === 'busy' && detail.state === 'uploaded') {
            changeUpload(FREE_STATE);

            onChange(detail.upload);
        }
    };

    const handleRemoveClick = (event: MouseEvent) => {
        event.stopPropagation();

        endUpload();

        onChange(null);
    };

    const handleRetryClick = (event: MouseEvent) => {
        event.stopPropagation();

        changeUpload({...FREE_STATE, name, state: 'busy'});
        setAttempt(attempt + 1);

        fieldRef.current?.focus();
    };

    useInsertionEffect(() => {
        const registration = registerFileField(tableKey, column, labelText);

        registration.setState(stateRef.current, canRetryRef.current);

        registrationRef.current = registration;

        return registration.remove;
    }, [column, labelText, tableKey]);

    useEffect(() => {
        if (!isPending && isCancelFocusedRef.current) {
            isCancelFocusedRef.current = false;

            fieldRef.current?.focus();
        }
    }, [isPending]);

    const buttonProps = {
        'aria-describedby': `${id}legend`,
        onKeyDown: handleEnterKeyDown,
        variant: 'secondary',
    } as const;

    return (
        <fieldset aria-describedby={isPending ? `${id}hold` : undefined} className="app-field" tabIndex={-1}>
            <legend id={`${id}legend`} style={BREAKING_STYLE}>
                {label}
            </legend>

            {createElement('filefield', {
                fileField: JSON.stringify(description),
                onFile: handleFile,
                onKeyDown: handleEnterKeyDown,
                ref: fieldRef,
            })}

            <small aria-live="polite" className="app-muted" id={`${id}status`} role="status" style={BREAKING_STYLE}>
                {isBusy && 'Uploading '}

                {(isBusy || file) && <span dir="auto">{isBusy ? name : file?.name}</span>}

                {!isBusy && file && `, ${formatFileSize(file.size)}`}
            </small>

            {state === 'failed' && (
                <small className="app-field-error" id={`${id}failure`} role="alert" style={BREAKING_STYLE}>
                    {message}
                </small>
            )}

            {isPending && (
                <small id={`${id}hold`} style={BREAKING_STYLE}>
                    {isBusy ? getBusyFileMessage(labelText) : getFailedFileMessage(labelText, canRetry)}
                </small>
            )}

            {(isPending || file) && (
                <div className="app-row" style={{gap: 8}}>
                    {canRetry && (
                        <Button {...buttonProps} onClick={handleRetryClick}>
                            Try again
                        </Button>
                    )}

                    {isPending && (
                        <Button
                            {...buttonProps}
                            onBlur={() => {
                                isCancelFocusedRef.current = false;
                            }}
                            onClick={handleCancelClick}
                            onFocus={() => {
                                isCancelFocusedRef.current = true;
                            }}
                        >
                            Cancel
                        </Button>
                    )}

                    {file && (
                        <Button {...buttonProps} disabled={disabled && !isPending} onClick={handleRemoveClick}>
                            Remove
                        </Button>
                    )}
                </div>
            )}

            {isTooLargeToShow && <small id={`${id}note`}>{NOT_SHOWN_MESSAGE}</small>}

            {hint && <small id={`${id}hint`}>{hint}</small>}

            {error && (
                <small className="app-field-error" id={`${id}error`} role="alert">
                    {error}
                </small>
            )}
        </fieldset>
    );
};

function toLabelText(label: ReactNode, column: unknown) {
    const text = typeof label === 'number' || typeof label === 'string' ? joinSpaces(String(label)) : '';

    return cutText(text || String(column), MAXIMUM_LABEL_LENGTH);
}
