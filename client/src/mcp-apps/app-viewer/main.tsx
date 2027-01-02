import '@/styles/index.css';
import {createFrameDocument} from '@/app-runtime/viewer/frameDocument';
import {frameScript, frameStyle, workerScript} from 'virtual:app-runtime';

import '../shared/mcpApp.css';
import {renderMcpApp} from '../shared/renderMcpApp';
import {AppViewRoot} from './AppViewRoot';
import {sampleData} from './sampleData';

renderMcpApp(
    <AppViewRoot
        frameDocument={createFrameDocument(frameScript, frameStyle)}
        runtimeScript={workerScript}
        sampleData={sampleData}
    />
);
