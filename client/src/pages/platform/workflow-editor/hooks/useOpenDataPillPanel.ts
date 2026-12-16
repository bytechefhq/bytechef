import useDataPillPanelStore from '@/pages/platform/workflow-editor/stores/useDataPillPanelStore';
import {useCallback, useEffect, useRef} from 'react';

export default function useOpenDataPillPanel(): () => void {
    const stopWaitingForContentRef = useRef<(() => void) | null>(null);

    const setDataPillPanelOpen = useDataPillPanelStore((state) => state.setDataPillPanelOpen);

    const stopWaitingForContent = useCallback(() => {
        stopWaitingForContentRef.current?.();

        stopWaitingForContentRef.current = null;
    }, []);

    const openDataPillPanel = useCallback(() => {
        stopWaitingForContent();

        if (useDataPillPanelStore.getState().dataPillPanelHasContent) {
            setDataPillPanelOpen(true);

            return;
        }

        const focusedElement = document.activeElement;

        if (!focusedElement || focusedElement === document.body) {
            return;
        }

        stopWaitingForContentRef.current = useDataPillPanelStore.subscribe(({dataPillPanelHasContent}) => {
            if (!dataPillPanelHasContent) {
                return;
            }

            stopWaitingForContent();

            if (document.activeElement === focusedElement) {
                setDataPillPanelOpen(true);
            }
        });
    }, [setDataPillPanelOpen, stopWaitingForContent]);

    useEffect(() => stopWaitingForContent, [stopWaitingForContent]);

    return openDataPillPanel;
}
