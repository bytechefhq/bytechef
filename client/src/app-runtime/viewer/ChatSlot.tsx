import {type CSSProperties, useLayoutEffect, useRef} from 'react';

import type {ChatHostI} from './chatHost';

interface ChatSlotProps {
    className?: string;
    host: ChatHostI;
    style?: CSSProperties;
}

export const ChatSlot = ({className, host, style}: ChatSlotProps) => {
    const slotRef = useRef<HTMLDivElement>(null);

    useLayoutEffect(() => {
        if (slotRef.current) {
            host.attach(slotRef.current);
        }

        return host.rememberPlace;
    }, [host]);

    return <div className={className} ref={slotRef} style={style} />;
};
