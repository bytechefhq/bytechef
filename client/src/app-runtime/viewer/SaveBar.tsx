import Button from '@/components/Button/Button';
import {type MouseEvent, type Ref} from 'react';

import {useEarlyInputGuard} from './useEarlyInputGuard';

interface SaveBarProps {
    fileName: string;
    isPartial?: boolean;
    onDismiss: () => void;
    onSave: () => void;
    ref?: Ref<HTMLDivElement>;
}

export const PARTIAL_FILE_TEXT = 'There are more rows than this file holds.';

export const SaveBar = ({fileName, isPartial, onDismiss, onSave, ref}: SaveBarProps) => {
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
        <div
            className="flex shrink-0 items-center gap-2 border-b border-stroke-neutral-secondary px-3 py-1 text-sm"
            onKeyDown={ignoreKeys}
            onKeyUp={ignoreKeys}
            ref={ref}
        >
            <div className="min-w-0 flex-1 break-words">
                <p>
                    The app prepared a file: <bdi>{fileName}</bdi>
                </p>

                {isPartial && <p className="text-content-warning-primary">{PARTIAL_FILE_TEXT}</p>}
            </div>

            <Button aria-label={`Save ${fileName}`} label="Save" onClick={save} size="sm" />

            <Button label="Dismiss" onClick={dismiss} size="sm" variant="ghost" />
        </div>
    );
};
