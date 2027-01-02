import {lazy, useMemo} from 'react';

import {SelectionBar} from './SelectionBar';
import {Viewer} from './Viewer';
import {ViewerBar} from './ViewerBar';
import {createHttpBackend} from './httpBackend';
import {usePanelDarkMode} from './usePanelDarkMode';

import type {ViewerModeType} from './loadApp';

const ChatPane = lazy(() => import('./chat/ChatPane'));

export interface ViewerPageProps {
    frameDocument: string;
    instanceId: string;
    mode: ViewerModeType;
    runtimeScript: string;
}

export const ViewerPage = ({frameDocument, instanceId, mode, runtimeScript}: ViewerPageProps) => {
    const backend = useMemo(() => createHttpBackend(instanceId, mode), [instanceId, mode]);

    const isInPanel = mode === 'preview' && window.parent !== window;

    const isDark = usePanelDarkMode(isInPanel);

    return (
        <Viewer
            ChatPane={ChatPane}
            backend={backend}
            frameDocument={frameDocument}
            isDark={isDark}
            isInPanel={isInPanel}
            mode={mode}
            renderBar={isInPanel ? undefined : (barProps) => <ViewerBar {...barProps} />}
            renderSelectionBar={isInPanel ? undefined : (selecting) => <SelectionBar selecting={selecting} />}
            runtimeScript={runtimeScript}
        />
    );
};
