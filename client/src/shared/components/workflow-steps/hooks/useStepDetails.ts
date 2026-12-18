import {useCallback, useEffect, useRef, useState} from 'react';

const OPEN_DELAY = 350;
/** Moving along the steps while reading should not make the user wait for each. */
const SWITCH_DELAY = 80;
/** Leaves time to move from the step to its details. */
const CLOSE_DELAY = 150;

interface OpenedStepI {
    drawingId: number;
    nodeIndex: number;
}

/** Which step of a drawing shows its details. Another drawing starts with none. */
const useStepDetails = (drawingId: number) => {
    const [openedStep, setOpenedStep] = useState<OpenedStepI | undefined>();

    const timeoutRef = useRef<ReturnType<typeof setTimeout> | undefined>(undefined);

    const openedIndex = openedStep?.drawingId === drawingId ? openedStep.nodeIndex : undefined;

    const keepOpen = useCallback(() => clearTimeout(timeoutRef.current), []);

    const close = useCallback(() => {
        clearTimeout(timeoutRef.current);

        setOpenedStep(undefined);
    }, []);

    const open = (nodeIndex: number) => {
        clearTimeout(timeoutRef.current);

        setOpenedStep({drawingId, nodeIndex});
    };

    const openSoon = (nodeIndex: number) => {
        clearTimeout(timeoutRef.current);

        if (nodeIndex !== openedIndex) {
            timeoutRef.current = setTimeout(
                () => setOpenedStep({drawingId, nodeIndex}),
                openedIndex === undefined ? OPEN_DELAY : SWITCH_DELAY
            );
        }
    };

    const closeSoon = () => {
        clearTimeout(timeoutRef.current);

        timeoutRef.current = setTimeout(() => setOpenedStep(undefined), CLOSE_DELAY);
    };

    useEffect(() => keepOpen, [keepOpen]);

    return {close, closeSoon, keepOpen, open, openSoon, openedIndex};
};

export default useStepDetails;
