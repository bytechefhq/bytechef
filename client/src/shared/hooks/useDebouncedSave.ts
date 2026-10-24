import {useCallback, useEffect, useRef} from 'react';

interface PendingSaveI<T> {
    serialized: string;
    value: T;
}

interface PendingSaveHandlerI {
    discard: () => void;
    flush: () => void;
}

const pendingSaveHandlers = new Set<PendingSaveHandlerI>();

export function discardPendingSaves() {
    pendingSaveHandlers.forEach((pendingSaveHandler) => pendingSaveHandler.discard());
}

export function flushPendingSaves() {
    pendingSaveHandlers.forEach((pendingSaveHandler) => pendingSaveHandler.flush());
}

export default function useDebouncedSave<T>(value: T, save: (value: T) => void, delayMs = 600) {
    const lastSavedRef = useRef<string>(JSON.stringify(value));
    const pendingSaveRef = useRef<PendingSaveI<T> | null>(null);
    const saveRef = useRef(save);

    saveRef.current = save;

    const flushPendingSave = useCallback(() => {
        const pendingSave = pendingSaveRef.current;

        if (!pendingSave) {
            return;
        }

        pendingSaveRef.current = null;
        lastSavedRef.current = pendingSave.serialized;

        saveRef.current(pendingSave.value);
    }, []);

    useEffect(() => {
        const serialized = JSON.stringify(value);

        if (serialized === lastSavedRef.current) {
            pendingSaveRef.current = null;

            return;
        }

        pendingSaveRef.current = {serialized, value};

        const timeout = setTimeout(flushPendingSave, delayMs);

        return () => clearTimeout(timeout);
    }, [delayMs, flushPendingSave, value]);

    const discardPendingSave = useCallback(() => {
        const pendingSave = pendingSaveRef.current;

        if (!pendingSave) {
            return;
        }

        pendingSaveRef.current = null;
        lastSavedRef.current = pendingSave.serialized;
    }, []);

    useEffect(() => {
        const pendingSaveHandler = {discard: discardPendingSave, flush: flushPendingSave};

        pendingSaveHandlers.add(pendingSaveHandler);

        return () => {
            pendingSaveHandlers.delete(pendingSaveHandler);

            flushPendingSave();
        };
    }, [discardPendingSave, flushPendingSave]);
}
