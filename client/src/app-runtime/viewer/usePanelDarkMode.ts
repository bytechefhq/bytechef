import {useCallback, useSyncExternalStore} from 'react';

export function usePanelDarkMode(isInPanel: boolean) {
    const subscribe = useCallback(
        (onChange: () => void) => {
            const panelRoot = isInPanel ? getPanelRoot() : undefined;

            if (!panelRoot) {
                return () => undefined;
            }

            const observer = new MutationObserver(onChange);

            observer.observe(panelRoot, {attributeFilter: ['class']});

            return () => observer.disconnect();
        },
        [isInPanel]
    );

    return useSyncExternalStore(subscribe, () => isInPanel && !!getPanelRoot()?.classList.contains('dark'));
}

function getPanelRoot() {
    try {
        return window.parent.document?.documentElement;
    } catch {
        return undefined;
    }
}
