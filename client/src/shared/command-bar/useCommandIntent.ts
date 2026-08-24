import {type CommandIntentKeyType} from '@/shared/command-bar/types';
import {useCommandIntentStore} from '@/shared/command-bar/useCommandIntentStore';
import {useEffect, useRef} from 'react';

export function useCommandIntent(
    key: CommandIntentKeyType,
    handler: (payload?: unknown) => void,
    enabled = false
): void {
    const handlerRef = useRef(handler);

    handlerRef.current = handler;

    const claim = useCommandIntentStore((state) => state.claim);
    const intent = useCommandIntentStore((state) => state.intent);

    useEffect(() => {
        if (!enabled || intent?.key !== key) {
            return;
        }

        const claimed = claim(key);

        if (claimed) {
            handlerRef.current(claimed.payload);
        }
    }, [claim, enabled, intent, key]);
}
