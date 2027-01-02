import {useInsertionEffect, useLayoutEffect, useRef} from 'react';

import {addAnsweredCallback} from './chats';

export function useChatAnswered(callback: () => void) {
    const callbackRef = useRef(callback);

    useInsertionEffect(() => {
        callbackRef.current = callback;
    });

    useLayoutEffect(() => addAnsweredCallback(() => callbackRef.current()), []);
}
