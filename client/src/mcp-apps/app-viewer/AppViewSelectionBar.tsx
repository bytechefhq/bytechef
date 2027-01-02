import {describePart} from '@/app-runtime/viewer/selection';
import {useEarlyInputGuard} from '@/app-runtime/viewer/useEarlyInputGuard';
import Button from '@/components/Button/Button';

import type {SelectedPartI} from '@/app-runtime/viewer/selection';
import type {MouseEvent} from 'react';

interface AppViewSelectionBarProps {
    onChange: () => void;
    part: SelectedPartI;
}

export const AppViewSelectionBar = ({onChange, part}: AppViewSelectionBarProps) => {
    const {ignoreKeys, refuseEarlyInput} = useEarlyInputGuard();

    const change = (event: MouseEvent) => {
        if (!refuseEarlyInput(event)) {
            onChange();
        }
    };

    return (
        <div
            className="flex shrink-0 flex-wrap items-center gap-2 border-b border-stroke-neutral-secondary px-3 py-1 text-sm"
            onKeyDown={ignoreKeys}
            onKeyUp={ignoreKeys}
        >
            <p className="min-w-0 flex-1 basis-60 break-words">
                Selected: <strong className="font-semibold">{describePart(part)}</strong>. Now write what should change.
            </p>

            <Button label="Change this" onClick={change} size="sm" variant="outline" />
        </div>
    );
};
