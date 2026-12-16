import {guardDomAgainstTranslation} from '@/shared/util/guardDomAgainstTranslation';
import {createRoot} from 'react-dom/client';
import {frameScript, frameStyle, workerScript} from 'virtual:app-runtime';

import '../../styles/index.css';
import {ViewerPage} from './ViewerPage';
import {createFrameDocument} from './frameDocument';

guardDomAgainstTranslation();

const searchParams = new URLSearchParams(window.location.search);

createRoot(document.getElementById('app-viewer')!).render(
    <ViewerPage
        frameDocument={createFrameDocument(frameScript, frameStyle)}
        instanceId={searchParams.get('instance') || ''}
        mode={searchParams.get('mode') === 'preview' ? 'preview' : 'published'}
        runtimeScript={workerScript}
    />
);
