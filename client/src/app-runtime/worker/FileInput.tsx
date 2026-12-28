import {
    type KeyboardEvent,
    type MouseEvent,
    type ReactNode,
    createElement,
    useEffect,
    useId,
    useInsertionEffect,
    useLayoutEffect,
    useRef,
    useState,
} from 'react';

import {formatFileSize} from '../shared/fileChecks';
import {getBusyFileMessage, getFailedFileMessage} from '../shared/fileMessages';
import {Button} from './components';
import {cutText} from './cutText';
import {reportError} from './errors';
import {
    type FileFieldRegistrationI,
    type FileFieldStateType,
    type FileValueI,
    isFileValue,
    isSameFile,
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
    isStopped: boolean;
    message: string;
    name: string;
    state: FileFieldStateType;
}

const BREAKING_STYLE = {overflowWrap: 'anywhere'} as const;
const FREE_STATE: UploadStateI = {canRetry: false, isStopped: false, message: '', name: '', state: 'free'};
const MAXIMUM_LABEL_LENGTH = 200;
const NOT_SHOWN_MESSAGE = 'This picture is too large to be shown. It can only be saved as a file.';
const SHOWN_PICTURE_TYPES = ['image/jpeg', 'image/png', 'image/webp'];
const WRONG_VALUE_MESSAGE =
    'The prop value of FileInput must be the value of a File column, what onChange gave, or null.';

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
    const ownValueRef = useRef<UploadedFileI | null>(undefined);
    const registrationRef = useRef<FileFieldRegistrationI>(null);
    const stateRef = useRef<FileFieldStateType>('free');
    const valueRef = useRef(value);

    const id = useId();

    const {canRetry, isStopped: wasStopped, message, name, state} = upload;

    const file = isFileValue(value) ? value : undefined;
    const isBusy = state === 'busy';
    const isMistake = value !== null && value !== undefined && !file;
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

    const changeOwnValue = (nextValue: UploadedFileI | null) => {
        ownValueRef.current = nextValue;

        onChange(nextValue);
    };

    const changeUpload = (nextUpload: Partial<UploadStateI> & Pick<UploadStateI, 'canRetry' | 'state'>) => {
        canRetryRef.current = nextUpload.canRetry;
        stateRef.current = nextUpload.state;

        registrationRef.current?.setState(nextUpload.state, nextUpload.canRetry);

        setUpload((previousUpload) => ({...previousUpload, ...nextUpload}));
    };

    const endUpload = (isStopped = false) => {
        changeUpload({canRetry: false, isStopped, message: '', state: 'free'});
        setCanceled(choiceRef.current);
    };

    const endUploadAndFocus = () => {
        isCancelFocusedRef.current = false;

        endUpload();

        fieldRef.current?.focus();
    };

    const handleCancelClick = (event: MouseEvent) => {
        event.stopPropagation();

        endUploadAndFocus();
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
        } else if (stateRef.current !== 'free' && detail.state === 'canceled') {
            changeUpload(FREE_STATE);
        } else if (stateRef.current === 'busy' && detail.state === 'failed') {
            changeUpload({canRetry: detail.canRetry, message: detail.message, state: 'failed'});
        } else if (stateRef.current === 'busy' && detail.state === 'uploaded') {
            changeUpload(FREE_STATE);

            changeOwnValue(detail.upload);
        }
    };

    const handleRemoveClick = (event: MouseEvent) => {
        event.stopPropagation();

        endUploadAndFocus();

        changeOwnValue(null);
    };

    const handleRetryClick = (event: MouseEvent) => {
        event.stopPropagation();

        changeUpload({canRetry: false, message: '', state: 'busy'});
        setAttempt(attempt + 1);

        fieldRef.current?.focus();
    };

    const buttonProps = {
        'aria-describedby': `${id}legend`,
        onKeyDown: handleEnterKeyDown,
        variant: 'secondary',
    } as const;

    useInsertionEffect(() => {
        const registration = registerFileField(tableKey, column, labelText);

        registration.setState(stateRef.current, canRetryRef.current);

        registrationRef.current = registration;

        return registration.remove;
    }, [column, labelText, tableKey]);

    useLayoutEffect(() => {
        const previousValue = valueRef.current;

        valueRef.current = value;

        if (isSameFile(value, previousValue)) {
            return;
        }

        const ownValue = ownValueRef.current;

        ownValueRef.current = undefined;

        if (stateRef.current !== 'free' && (ownValue === undefined || !isSameFile(value, ownValue))) {
            endUpload(true);
        } else if (wasStopped && stateRef.current === 'free') {
            changeUpload(FREE_STATE);
        }
    });

    useEffect(() => {
        if (isMistake) {
            reportError(new Error(WRONG_VALUE_MESSAGE), 'render');
        }
    }, [isMistake]);

    useEffect(() => {
        if (!isPending && isCancelFocusedRef.current) {
            isCancelFocusedRef.current = false;

            fieldRef.current?.focus();
        }
    }, [isPending]);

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

                {wasStopped && (
                    <span style={{display: 'block'}}>
                        The upload of &quot;<span dir="auto">{name}</span>&quot; was stopped because the form changed.
                        Choose the file again if you still need it.
                    </span>
                )}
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
