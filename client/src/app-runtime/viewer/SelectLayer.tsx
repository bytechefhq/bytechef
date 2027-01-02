import {type KeyboardEvent, type MouseEvent, type PointerEvent, useEffect, useId, useRef} from 'react';

import {describePart} from './selection';

import type {StepType} from '../frame/frameProtocol';
import type {SelectingType} from './useSelecting';

const LINE_HEIGHT = 16;
const TAP_DISTANCE = 10;

const STEPS: Record<string, StepType> = {
    ArrowDown: 'next',
    ArrowLeft: 'previous',
    ArrowRight: 'next',
    ArrowUp: 'previous',
    End: 'last',
    Home: 'first',
};

export const SelectLayer = ({
    selecting: {
        choose,
        confirm,
        end,
        hover,
        outline: {part, rect},
        scroll,
        step,
    },
}: {
    selecting: SelectingType;
}) => {
    const descriptionId = useId();

    const layerRef = useRef<HTMLDivElement>(null);
    const touchRef = useRef<{isMoved: boolean; x: number; y: number} | undefined>(undefined);

    const toPoint = ({clientX, clientY}: {clientX: number; clientY: number}) => {
        const {left, top} = layerRef.current!.getBoundingClientRect();

        return {x: clientX - left, y: clientY - top};
    };

    const handleClick = (event: MouseEvent) => {
        const touch = touchRef.current;

        touchRef.current = undefined;

        if (!touch?.isMoved) {
            void choose(toPoint(event), !touch);
        }
    };

    const handleKeyDown = (event: KeyboardEvent) => {
        if (event.key === 'Escape') {
            event.preventDefault();

            end();
        } else if (event.key === 'Enter') {
            event.preventDefault();

            confirm();
        } else if (Object.hasOwn(STEPS, event.key)) {
            event.preventDefault();

            void step(STEPS[event.key]);
        }
    };

    const handlePointerDown = ({clientX, clientY, pointerType}: PointerEvent) => {
        touchRef.current = pointerType === 'touch' ? {isMoved: false, x: clientX, y: clientY} : undefined;
    };

    const handlePointerMove = (event: PointerEvent) => {
        const {clientX, clientY, pointerType} = event;

        if (pointerType !== 'touch') {
            void hover(toPoint(event));

            return;
        }

        const touch = touchRef.current;

        if (!touch) {
            return;
        }

        const deltaX = touch.x - clientX;
        const deltaY = touch.y - clientY;

        if (touch.isMoved || Math.hypot(deltaX, deltaY) > TAP_DISTANCE) {
            touchRef.current = {isMoved: true, x: clientX, y: clientY};

            scroll(toPoint(event), deltaX, deltaY);
        }
    };

    useEffect(() => {
        layerRef.current?.focus({preventScroll: true});
    }, []);

    useEffect(() => {
        const layer = layerRef.current!;

        const handleWheel = (event: WheelEvent) => {
            const {clientX, clientY, deltaMode, deltaX, deltaY} = event;

            event.preventDefault();

            const {height, left, top} = layer.getBoundingClientRect();

            const unit = [1, LINE_HEIGHT, height][deltaMode] ?? 1;

            scroll({x: clientX - left, y: clientY - top}, deltaX * unit, deltaY * unit);
        };

        layer.addEventListener('wheel', handleWheel, {passive: false});

        return () => layer.removeEventListener('wheel', handleWheel);
    }, [scroll]);

    return (
        <div
            aria-describedby={descriptionId}
            aria-label="Select a part of the app"
            className="absolute inset-0 cursor-crosshair touch-none overflow-hidden outline-none focus-visible:ring-2 focus-visible:ring-stroke-brand-primary focus-visible:ring-inset"
            onClick={handleClick}
            onKeyDown={handleKeyDown}
            onPointerDown={handlePointerDown}
            onPointerMove={handlePointerMove}
            ref={layerRef}
            role="application"
            tabIndex={0}
        >
            <p className="sr-only" id={descriptionId}>
                Go through the parts with the arrow keys. Press Enter to select and Escape to leave.
            </p>

            <p aria-live="polite" className="sr-only" role="status">
                {part ? `${describePart({...part, column: undefined})}, line ${part.line}` : ''}
            </p>

            {rect && (
                <div
                    className="pointer-events-none absolute border-2 border-stroke-brand-primary bg-surface-brand-primary/10"
                    data-testid="select-outline"
                    style={{height: rect.height, left: rect.x, top: rect.y, width: rect.width}}
                />
            )}
        </div>
    );
};
