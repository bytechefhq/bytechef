import {useEffect, useRef} from 'react';
import {toast} from 'sonner';

export function useReportQueryError(action: string, error: Error | null) {
    const lastReportedMessageRef = useRef<string | null>(null);

    useEffect(() => {
        if (!error) {
            lastReportedMessageRef.current = null;

            return;
        }

        const message = error.message ?? `${action} failed`;

        if (lastReportedMessageRef.current === message) {
            return;
        }

        lastReportedMessageRef.current = message;

        console.error(`${action} failed:`, error);

        toast.error(message);
    }, [action, error]);
}

export function reportMutationError(action: string, error: Error) {
    const message = error?.message ? error.message : `${action} failed`;

    console.error(`${action} failed:`, error);

    toast.error(message);
}
