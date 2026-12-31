import {type RefObject, useCallback, useEffect, useRef, useState} from 'react';

import {SessionEndedError} from './callSender';
import {deleteSelection, loadSelection, saveSelection} from './previewSelection';
import {type SelectedPartI, findChatLine, findPart} from './selection';

import type {PointI, RectI, StepType} from '../frame/frameProtocol';
import type {AppSessionI} from './appSession';
import type {LocatedElementI} from './elementQuestions';
import type {SourceElementI} from './sourceElements';

interface OutlineI {
    part?: SelectedPartI;
    rect?: RectI;
}

interface SavedSelectionI {
    part: SelectedPartI;
    sha256: string;
}

interface UseSelectingProps {
    elements?: SourceElementI[];
    instanceId: string;
    isPreview: boolean;
    onSessionEnded: () => void;
    sessionRef: RefObject<AppSessionI | null>;
    sha256?: string;
}

const NO_OUTLINE: OutlineI = {};
const NOT_FOUND_MESSAGE = 'This part could not be found.';
const SELECTION_TIME = 3_600_000;

export function useSelecting({elements, instanceId, isPreview, onSessionEnded, sessionRef, sha256}: UseSelectingProps) {
    const [isSelecting, setIsSelecting] = useState(false);
    const [message, setMessage] = useState<string | undefined>(undefined);
    const [outline, setOutline] = useState(NO_OUTLINE);
    const [selection, setSelection] = useState<SavedSelectionI | undefined>(undefined);

    const buttonRef = useRef<HTMLButtonElement>(null);
    const isAskingRef = useRef(false);
    const isForgottenRef = useRef(false);
    const isHoveringRef = useRef(false);
    const nextPointRef = useRef<PointI | undefined>(undefined);
    const saveCountRef = useRef(0);

    const selectedPart = selection && selection.sha256 === sha256 ? selection.part : undefined;

    const fail = useCallback(
        (error: unknown, text: string) => {
            if (error instanceof SessionEndedError) {
                onSessionEnded();
            } else {
                setMessage(error instanceof Error ? `${text} ${error.message}` : text);
            }
        },
        [onSessionEnded]
    );

    const forget = useCallback(() => {
        isForgottenRef.current = true;
        saveCountRef.current++;

        setSelection(undefined);
    }, []);

    const reset = useCallback(() => {
        nextPointRef.current = undefined;

        setIsSelecting(false);
        setOutline(NO_OUTLINE);
    }, []);

    const end = useCallback(
        (isFocusReturned = true) => {
            sessionRef.current?.setSelecting(false);

            reset();

            if (isFocusReturned) {
                buttonRef.current?.focus();
            }
        },
        [reset, sessionRef]
    );

    const start = useCallback(() => {
        setMessage(undefined);

        sessionRef.current?.setSelecting(true);
    }, [sessionRef]);

    const clear = useCallback(async () => {
        forget();
        setMessage(undefined);

        buttonRef.current?.focus();

        try {
            await deleteSelection(instanceId);
        } catch (error) {
            fail(error, 'The selection could not be removed.');
        }
    }, [fail, forget, instanceId]);

    const select = useCallback(
        async (part: SelectedPartI | undefined) => {
            if (!part || !sha256) {
                setMessage(NOT_FOUND_MESSAGE);

                return;
            }

            end();
            setMessage(undefined);

            isForgottenRef.current = false;

            const saveCount = ++saveCountRef.current;

            try {
                const savedPart = await saveSelection(instanceId, sha256, part);

                if (saveCount === saveCountRef.current) {
                    setSelection({part: savedPart, sha256});
                } else if (isForgottenRef.current) {
                    await deleteSelection(instanceId);
                }
            } catch (error) {
                if (saveCount === saveCountRef.current) {
                    setSelection(undefined);
                    fail(error, 'The selection could not be saved.');
                }
            }
        },
        [end, fail, instanceId, sha256]
    );

    const toPart = useCallback(
        (element: LocatedElementI | undefined) =>
            element?.line === undefined || !elements ? undefined : findPart(elements, element.line, element.column),
        [elements]
    );

    const hover = useCallback(
        async (point: PointI) => {
            if (outline.part) {
                return;
            }

            nextPointRef.current = point;

            if (isHoveringRef.current || isAskingRef.current) {
                return;
            }

            isHoveringRef.current = true;

            while (nextPointRef.current && !isAskingRef.current) {
                const hoveredPoint = nextPointRef.current;

                nextPointRef.current = undefined;

                const element = await sessionRef.current?.locate({point: hoveredPoint, withLine: false});

                if (element) {
                    setOutline((currentOutline) => (currentOutline.part ? currentOutline : {rect: element.rect}));
                }
            }

            isHoveringRef.current = false;
        },
        [outline.part, sessionRef]
    );

    const ask = useCallback(
        async (target: Parameters<AppSessionI['locate']>[0]) => {
            isAskingRef.current = true;
            nextPointRef.current = undefined;

            const element = await sessionRef.current?.locate(target);

            isAskingRef.current = false;

            return element;
        },
        [sessionRef]
    );

    const choose = useCallback(
        async (point: PointI, isConfirmed: boolean) => {
            if (isAskingRef.current) {
                return;
            }

            const element = await ask({point, withLine: true});

            const part = toPart(element);

            if (isConfirmed) {
                await select(part);
            } else {
                setMessage(part ? undefined : NOT_FOUND_MESSAGE);
                setOutline({part, rect: element?.rect});
            }
        },
        [ask, select, toPart]
    );

    const step = useCallback(
        async (stepType: StepType) => {
            if (isAskingRef.current) {
                return;
            }

            const element = await ask({step: stepType});

            if (element?.line !== undefined) {
                setMessage(undefined);
                setOutline({part: toPart(element), rect: element.rect});
            }
        },
        [ask, toPart]
    );

    const confirm = useCallback(() => {
        if (outline.part) {
            void select(outline.part);
        }
    }, [outline.part, select]);

    const selectChat = useCallback(() => {
        const line = elements && findChatLine(elements);

        void select(line === undefined ? undefined : findPart(elements!, line));
    }, [elements, select]);

    const scroll = useCallback(
        (point: PointI, deltaX: number, deltaY: number) => {
            sessionRef.current?.scroll(point, deltaX, deltaY);

            if (outline.part) {
                setOutline({part: outline.part});
            } else {
                void hover(point);
            }
        },
        [hover, outline.part, sessionRef]
    );

    const forgetFromParent = useCallback(
        ({data, origin, source}: MessageEvent<unknown>) => {
            if (
                origin === window.location.origin &&
                source === window.parent &&
                window.parent !== window &&
                (data as {kind?: unknown} | null)?.kind === 'forgetAppSelection'
            ) {
                forget();
            }
        },
        [forget]
    );

    useEffect(() => {
        if (!isPreview || !sha256) {
            return;
        }

        const saveCount = saveCountRef.current;

        loadSelection(instanceId)
            .then((savedSelection) => {
                if (savedSelection && saveCount === saveCountRef.current) {
                    setSelection(savedSelection);
                }
            })
            .catch((error: unknown) => {
                if (error instanceof Error) {
                    console.warn(`The selected part could not be loaded. ${error.message}`);
                }
            });
    }, [instanceId, isPreview, sha256]);

    useEffect(() => {
        if (!isPreview) {
            return;
        }

        window.addEventListener('message', forgetFromParent);

        return () => window.removeEventListener('message', forgetFromParent);
    }, [forgetFromParent, isPreview]);

    useEffect(() => {
        if (!selection) {
            return;
        }

        const timeoutId = setTimeout(forget, SELECTION_TIME);

        return () => clearTimeout(timeoutId);
    }, [forget, selection]);

    useEffect(() => {
        if (isPreview && window.parent !== window) {
            window.parent.postMessage(
                {instanceId, kind: 'appSelection', selection: selectedPart ?? null},
                window.location.origin
            );
        }
    }, [instanceId, isPreview, selectedPart]);

    return {
        buttonRef,
        choose,
        clear,
        confirm,
        end,
        hover,
        isSelecting,
        message,
        outline,
        receiveSelecting: setIsSelecting,
        reset,
        scroll,
        select,
        selectChat,
        selectedPart,
        start,
        step,
    };
}

export type SelectingType = ReturnType<typeof useSelecting>;
