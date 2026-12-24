import Button from '@/components/Button/Button';
import {type MouseEvent, type Ref} from 'react';

import {useEarlyInputGuard} from './useEarlyInputGuard';

interface SaveBarProps {
    fileName: string;
    onDismiss: () => void;
    onSave: () => void;
    ref?: Ref<HTMLDivElement>;
}

export const SaveBar = ({fileName, onDismiss, onSave, ref}: SaveBarProps) => {
    const {ignoreKeys, isTooEarly} = useEarlyInputGuard();

    const dismiss = (event: MouseEvent) => {
        if (!isTooEarly(event)) {
            onDismiss();
        }
    };

    const save = (event: MouseEvent) => {
        if (!isTooEarly(event)) {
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
            <p className="min-w-0 flex-1 break-words">
                The app prepared a file: <bdi>{fileName}</bdi>
            </p>

            <Button aria-label={`Save ${fileName}`} label="Save" onClick={save} size="sm" />

            <Button label="Dismiss" onClick={dismiss} size="sm" variant="ghost" />
        </div>
    );
};
