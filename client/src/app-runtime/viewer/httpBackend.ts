import {createCallSender} from './callSender';
import {createEndMemory} from './endMemory';
import {createFileTransfers} from './fileTransfers';
import {type ViewerModeType, loadApp, loadSourceState} from './loadApp';
import {postPreviewReport} from './postPreviewReport';
import {deleteSelection, loadSelection, saveSelection} from './previewSelection';

import type {ViewerBackendI} from './viewerBackend';

export function createHttpBackend(instanceId: string, mode: ViewerModeType): ViewerBackendI {
    return {
        createCallSender: () => createCallSender(instanceId),
        createEndMemory: ({user}) => createEndMemory(instanceId, user.id),
        createFileTransfers: ({maxFileSizeBytes}, events) =>
            createFileTransfers({...events, instanceId, maxFileSizeBytes}),
        deleteSelection: () => deleteSelection(instanceId),
        id: instanceId,
        loadApp: () => loadApp(instanceId, mode),
        loadSelection: () => loadSelection(instanceId),
        loadSourceState: () => loadSourceState(instanceId),
        openLink: ({href}) => {
            window.open(href, '_blank', 'noopener,noreferrer');
        },
        ownAddresses: [window.location.origin],
        saveSelection: (sha256, part) => saveSelection(instanceId, sha256, part),
        ...(mode === 'preview' && {sendReport: (report) => postPreviewReport(instanceId, report)}),
    };
}
