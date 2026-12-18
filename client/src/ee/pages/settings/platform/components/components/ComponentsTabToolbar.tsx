import {type ReactNode, createContext, useContext, useMemo, useState} from 'react';
import {createPortal} from 'react-dom';

interface ComponentsTabToolbarContextI {
    countSlot: HTMLElement | null;
    setCountSlot: (countSlot: HTMLElement | null) => void;
    setToolbarSlot: (toolbarSlot: HTMLElement | null) => void;
    toolbarSlot: HTMLElement | null;
}

const ComponentsTabToolbarContext = createContext<ComponentsTabToolbarContextI>({
    countSlot: null,
    setCountSlot: () => {},
    setToolbarSlot: () => {},
    toolbarSlot: null,
});

export const ComponentsTabToolbarProvider = ({children}: {children: ReactNode}) => {
    const [countSlot, setCountSlot] = useState<HTMLElement | null>(null);
    const [toolbarSlot, setToolbarSlot] = useState<HTMLElement | null>(null);

    const value = useMemo(
        () => ({countSlot, setCountSlot, setToolbarSlot, toolbarSlot}),
        [countSlot, setCountSlot, setToolbarSlot, toolbarSlot]
    );

    return <ComponentsTabToolbarContext.Provider value={value}>{children}</ComponentsTabToolbarContext.Provider>;
};

export const ComponentsTabCountSlot = () => {
    const {setCountSlot} = useContext(ComponentsTabToolbarContext);

    return <span className="empty:hidden" ref={setCountSlot} />;
};

export const ComponentsTabToolbarSlot = () => {
    const {setToolbarSlot} = useContext(ComponentsTabToolbarContext);

    return <div className="ml-auto flex items-center gap-2 empty:hidden" ref={setToolbarSlot} />;
};

interface ComponentsTabToolbarProps {
    children: ReactNode;
    count?: number;
    countLabel?: string;
}

const ComponentsTabToolbar = ({children, count, countLabel}: ComponentsTabToolbarProps) => {
    const {countSlot, toolbarSlot} = useContext(ComponentsTabToolbarContext);

    return (
        <>
            {countSlot &&
                count !== undefined &&
                createPortal(
                    <span
                        aria-label={`${count} ${countLabel}`}
                        className="text-xs text-content-neutral-secondary tabular-nums"
                    >
                        {count}
                    </span>,
                    countSlot
                )}

            {toolbarSlot && createPortal(children, toolbarSlot)}
        </>
    );
};

export default ComponentsTabToolbar;
