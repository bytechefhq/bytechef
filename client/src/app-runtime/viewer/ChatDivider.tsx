import {type KeyboardEvent, type PointerEvent, useState} from 'react';
import {twMerge} from 'tailwind-merge';

import {MAXIMUM_CHAT_WIDTH} from '../shared/chatRequest';

interface ChatDividerProps {
    isChatRight: boolean;
    minimumWidth: number;
    onChange: (width: number) => void;
    width: number;
}

const KEY_STEP = 2;

export const ChatDivider = ({isChatRight, minimumWidth, onChange, width}: ChatDividerProps) => {
    const [isDragging, setIsDragging] = useState(false);

    const endDrag = () => setIsDragging(false);

    const startDrag = (event: PointerEvent<HTMLDivElement>) => {
        if (event.button === 0) {
            event.currentTarget.setPointerCapture(event.pointerId);

            setIsDragging(true);
        }
    };

    const drag = ({clientX, currentTarget}: PointerEvent<HTMLDivElement>) => {
        if (isDragging && currentTarget.parentElement) {
            const {left, right, width: pageWidth} = currentTarget.parentElement.getBoundingClientRect();

            onChange(((isChatRight ? right - clientX : clientX - left) / pageWidth) * 100);
        }
    };

    const changeWithKey = (event: KeyboardEvent) => {
        const direction = isChatRight ? -1 : 1;

        const newWidth = {
            ArrowLeft: width - KEY_STEP * direction,
            ArrowRight: width + KEY_STEP * direction,
            End: MAXIMUM_CHAT_WIDTH,
            Home: minimumWidth,
        }[event.key];

        if (newWidth !== undefined) {
            event.preventDefault();

            onChange(newWidth);
        }
    };

    return (
        <>
            <div
                aria-label="Width of the chat"
                aria-orientation="vertical"
                aria-valuemax={MAXIMUM_CHAT_WIDTH}
                aria-valuemin={minimumWidth}
                aria-valuenow={Math.round(width)}
                className={twMerge(
                    'relative z-10 w-px shrink-0 cursor-col-resize touch-none bg-stroke-neutral-secondary outline-none',
                    'after:absolute after:inset-y-0 after:-left-1.5 after:w-3',
                    'hover:bg-stroke-brand-focus focus-visible:w-1 focus-visible:bg-stroke-brand-focus',
                    isDragging && 'bg-stroke-brand-focus'
                )}
                onKeyDown={changeWithKey}
                onLostPointerCapture={endDrag}
                onPointerCancel={endDrag}
                onPointerDown={startDrag}
                onPointerMove={drag}
                onPointerUp={endDrag}
                role="separator"
                tabIndex={0}
            />

            {isDragging && <div className="fixed inset-0 z-[5] cursor-col-resize" />}
        </>
    );
};
