import Button from '@/components/Button/Button';
import {XIcon} from 'lucide-react';

import {describePart} from './selection';

import type {SelectingType} from './useSelecting';

export const SelectingBar = ({
    selecting: {
        confirm,
        outline: {part},
    },
}: {
    selecting: SelectingType;
}) => (
    <div className="flex shrink-0 flex-wrap items-center gap-2 border-b border-stroke-neutral-secondary px-3 py-1 text-sm">
        <p className="min-w-0 flex-1 basis-60 break-words">
            {part
                ? `${describePart({...part, column: undefined})}, line ${part.line}`
                : 'Click the part of the app you want to change. Press Escape to leave.'}
        </p>

        {part && (
            <Button
                label="Select this"
                onClick={confirm}
                onMouseDown={(event) => event.preventDefault()}
                size="sm"
                variant="outline"
            />
        )}
    </div>
);

export const SelectionBar = ({selecting: {clear, selectedPart}}: {selecting: SelectingType}) =>
    selectedPart && (
        <div className="flex shrink-0 flex-wrap items-center gap-2 border-b border-stroke-neutral-secondary px-3 py-1 text-sm">
            <p className="min-w-0 flex-1 basis-60 break-words">
                Selected: <strong className="font-semibold">{describePart(selectedPart)}</strong>. Now say in the AI Hub
                what should change. Claude works too, if you connected it to ByteChef.
            </p>

            <Button icon={<XIcon />} label="Clear" onClick={() => void clear()} size="sm" variant="ghost" />
        </div>
    );
