import {type KeyboardEvent, type SyntheticEvent, useCallback, useEffect, useMemo, useRef} from 'react';

export interface EarlyInputGuardI {
    hasMouseMoved: () => boolean;
    ignoreKeys: (event: KeyboardEvent) => void;
    isTooEarly: (event: SyntheticEvent<Element, UIEvent>) => boolean;
}

interface PointI {
    x: number;
    y: number;
}

const EARLY_TIME = 500;
const MINIMUM_MOVEMENT = 10;

export function useEarlyInputGuard(): EarlyInputGuardI {
    const hasMovedRef = useRef(false);
    const isMouseRef = useRef(true);
    const isSpacePressedRef = useRef(false);
    const pressTimeRef = useRef(-Infinity);
    const startPointRef = useRef<PointI | undefined>(undefined);
    const startTimeRef = useRef(Infinity);

    const hasMouseMoved = useCallback(() => !isMouseRef.current || hasMovedRef.current, []);

    const isTooEarly = useCallback(({nativeEvent: {detail, timeStamp}}: SyntheticEvent<Element, UIEvent>) => {
        const inputTime = detail > 0 ? Math.min(pressTimeRef.current, timeStamp) : timeStamp;

        return inputTime - startTimeRef.current < EARLY_TIME;
    }, []);

    const ignoreKeys = useCallback(
        (event: KeyboardEvent) => {
            const {key, repeat, type} = event;

            if (key !== 'Enter' && key !== ' ') {
                return;
            }

            if (type === 'keyup') {
                if (key === ' ' && !isSpacePressedRef.current) {
                    event.preventDefault();
                }

                isSpacePressedRef.current = false;
            } else if (repeat || isTooEarly(event)) {
                event.preventDefault();
            } else if (key === ' ') {
                isSpacePressedRef.current = true;
            }
        },
        [isTooEarly]
    );

    useEffect(() => {
        const start = () => {
            startTimeRef.current = performance.now();
        };

        let frameId = requestAnimationFrame(() => {
            frameId = requestAnimationFrame(start);
        });

        const followPointer = ({clientX, clientY, pointerType, timeStamp, type}: PointerEvent) => {
            const isMouse = pointerType !== 'pen' && pointerType !== 'touch';

            if (type === 'pointerdown') {
                isMouseRef.current = isMouse;
                pressTimeRef.current = timeStamp;
            }

            if (!isMouse || timeStamp < startTimeRef.current) {
                return;
            }

            const startPoint = (startPointRef.current ??= {x: clientX, y: clientY});

            if (Math.hypot(clientX - startPoint.x, clientY - startPoint.y) >= MINIMUM_MOVEMENT) {
                hasMovedRef.current = true;
            }
        };

        const followClick = ({detail}: MouseEvent) => {
            if (detail === 0) {
                isMouseRef.current = false;
            }
        };

        window.addEventListener('click', followClick, true);
        window.addEventListener('pointerdown', followPointer, true);
        window.addEventListener('pointermove', followPointer, true);

        return () => {
            cancelAnimationFrame(frameId);

            window.removeEventListener('click', followClick, true);
            window.removeEventListener('pointerdown', followPointer, true);
            window.removeEventListener('pointermove', followPointer, true);
        };
    }, []);

    return useMemo(() => ({hasMouseMoved, ignoreKeys, isTooEarly}), [hasMouseMoved, ignoreKeys, isTooEarly]);
}
