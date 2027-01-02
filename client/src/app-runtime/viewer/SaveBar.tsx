import Button from '@/components/Button/Button';
import {type MouseEvent, type Ref} from 'react';

import {useEarlyInputGuard} from './useEarlyInputGuard';

interface LoadingBarProps {
    onCancel: () => void;
    ref?: Ref<HTMLDivElement>;
}

interface SaveBarProps {
    fileName: string;
    isPartial?: boolean;
    isStored?: boolean;
    onDismiss: () => void;
    onSave: () => void;
    ref?: Ref<HTMLDivElement>;
}

export const LOADING_FILE_TEXT = 'Getting the file\u2026';
export const PARTIAL_FILE_TEXT = 'There are more rows than this file holds.';
export const PREPARED_FILE_TEXT = 'The app prepared a file:';
export const STORED_FILE_TEXT = 'The file is ready:';

const BAR_CLASS_NAME = 'flex shrink-0 items-center gap-2 border-b border-stroke-neutral-secondary px-3 py-1 text-sm';

export const LoadingBar = ({onCancel, ref}: LoadingBarProps) => {
    const {ignoreKeys, refuseEarlyInput} = useEarlyInputGuard();

    const cancel = (event: MouseEvent) => {
        if (!refuseEarlyInput(event)) {
            onCancel();
        }
    };

    return (
        <div className={BAR_CLASS_NAME} onKeyDown={ignoreKeys} onKeyUp={ignoreKeys} ref={ref}>
            <p className="min-w-0 flex-1 break-words">{LOADING_FILE_TEXT}</p>

            <Button label="Cancel" onClick={cancel} size="sm" variant="ghost" />
        </div>
    );
};

export const SaveBar = ({fileName, isPartial, isStored, onDismiss, onSave, ref}: SaveBarProps) => {
    const {ignoreKeys, refuseEarlyInput} = useEarlyInputGuard();

    const dismiss = (event: MouseEvent) => {
        if (!refuseEarlyInput(event)) {
            onDismiss();
        }
    };

    const save = (event: MouseEvent) => {
        if (!refuseEarlyInput(event)) {
            onSave();
        }
    };

    return (
        <div className={BAR_CLASS_NAME} onKeyDown={ignoreKeys} onKeyUp={ignoreKeys} ref={ref}>
            <div className="min-w-0 flex-1 break-words">
                <p>
                    {isStored ? STORED_FILE_TEXT : PREPARED_FILE_TEXT} <bdi>{fileName}</bdi>
                </p>

                {isPartial && <p className="text-content-warning-primary">{PARTIAL_FILE_TEXT}</p>}
            </div>

            <Button aria-label={`Save ${fileName}`} label="Save" onClick={save} size="sm" />

            <Button label="Dismiss" onClick={dismiss} size="sm" variant="ghost" />
        </div>
    );
};
