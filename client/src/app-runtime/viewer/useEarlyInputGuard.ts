import {type KeyboardEvent, type SyntheticEvent, useCallback, useLayoutEffect, useMemo, useRef} from 'react';

export interface EarlyInputGuardI {
    hasMouseMoved: () => boolean;
    ignoreKeys: (event: KeyboardEvent) => void;
    refuseEarlyInput: (event: SyntheticEvent<Element, UIEvent>) => boolean;
    restart: () => void;
}

interface PointI {
    x: number;
    y: number;
}

const EARLY_TIME = 500;
const MINIMUM_MOVEMENT = 10;
const POINTER_TYPES_WITHOUT_TOUCH = ['', 'mouse'];

export function useEarlyInputGuard(fadeInTime = 0): EarlyInputGuardI {
    const frameIdRef = useRef(0);
    const hasMovedRef = useRef(false);
    const hasRefusedUnseenPressRef = useRef(false);
    const isMouseRef = useRef(true);
    const isSpacePressedRef = useRef(false);
    const pressTimeRef = useRef(Infinity);
    const shownTimeRef = useRef(Infinity);
    const startPointRef = useRef<PointI | undefined>(undefined);
    const startTimeRef = useRef(Infinity);

    const hasMouseMoved = useCallback(() => !isMouseRef.current || hasMovedRef.current, []);

    const refuseEarlyTime = useCallback((inputTime: number, restartTime: number) => {
        if (inputTime - startTimeRef.current >= EARLY_TIME) {
            return false;
        }

        startTimeRef.current = Math.max(startTimeRef.current, restartTime);

        return true;
    }, []);

    const refuseEarlyInput = useCallback(
        ({nativeEvent}: SyntheticEvent<Element, UIEvent>) => {
            const {detail, timeStamp} = nativeEvent;
            const {pointerType} = nativeEvent as Partial<PointerEvent>;

            const isOtherPointer = isMouseRef.current && (pointerType === 'pen' || pointerType === 'touch');
            const isUnseenPress = detail > 0 && (pressTimeRef.current === Infinity || isOtherPointer);
            const canBeTouch =
                navigator.maxTouchPoints > 0 ||
                pointerType === undefined ||
                !POINTER_TYPES_WITHOUT_TOUCH.includes(pointerType);

            if (isUnseenPress && canBeTouch && !hasRefusedUnseenPressRef.current) {
                hasRefusedUnseenPressRef.current = true;
                startTimeRef.current = Math.max(startTimeRef.current, timeStamp);

                return true;
            }

            const inputTime = detail > 0 ? Math.min(pressTimeRef.current, timeStamp) : timeStamp;

            return refuseEarlyTime(inputTime, timeStamp);
        },
        [refuseEarlyTime]
    );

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
            } else if (repeat || refuseEarlyInput(event)) {
                event.preventDefault();
            } else if (key === ' ') {
                isSpacePressedRef.current = true;
            }
        },
        [refuseEarlyInput]
    );

    const restart = useCallback(() => {
        hasMovedRef.current = false;
        hasRefusedUnseenPressRef.current = false;
        isSpacePressedRef.current = false;
        shownTimeRef.current = Infinity;
        startPointRef.current = undefined;
        startTimeRef.current = Infinity;

        const start = () => {
            shownTimeRef.current = performance.now();
            startTimeRef.current = shownTimeRef.current + fadeInTime;
        };

        cancelAnimationFrame(frameIdRef.current);

        frameIdRef.current = requestAnimationFrame(() => {
            frameIdRef.current = requestAnimationFrame(start);
        });
    }, [fadeInTime]);

    useLayoutEffect(() => {
        restart();

        const followPointer = ({clientX, clientY, pointerType, timeStamp, type}: PointerEvent) => {
            const isMouse = pointerType !== 'pen' && pointerType !== 'touch';

            if (type === 'pointerdown') {
                isMouseRef.current = isMouse;
                pressTimeRef.current = timeStamp;

                refuseEarlyTime(timeStamp, timeStamp);
            }

            if (!isMouse || timeStamp < shownTimeRef.current) {
                return;
            }

            const startPoint = (startPointRef.current ??= {x: clientX, y: clientY});

            if (Math.hypot(clientX - startPoint.x, clientY - startPoint.y) >= MINIMUM_MOVEMENT) {
                hasMovedRef.current = true;
            }
        };

        const followClick = ({detail}: MouseEvent) => {
            if (detail === 0 || pressTimeRef.current === Infinity) {
                isMouseRef.current = false;
            }
        };

        const forgetPress = ({detail}: MouseEvent) => {
            if (detail > 0) {
                pressTimeRef.current = Infinity;
            }
        };

        window.addEventListener('click', followClick, true);
        window.addEventListener('click', forgetPress);
        window.addEventListener('pointerdown', followPointer, true);
        window.addEventListener('pointermove', followPointer, true);

        return () => {
            cancelAnimationFrame(frameIdRef.current);

            window.removeEventListener('click', followClick, true);
            window.removeEventListener('click', forgetPress);
            window.removeEventListener('pointerdown', followPointer, true);
            window.removeEventListener('pointermove', followPointer, true);
        };
    }, [refuseEarlyTime, restart]);

    return useMemo(
        () => ({hasMouseMoved, ignoreKeys, refuseEarlyInput, restart}),
        [hasMouseMoved, ignoreKeys, refuseEarlyInput, restart]
    );
}
