import type {FileEventDetailType, SavedFileDescriptionI} from '../../worker/protocol';
import type {ElementNodeI} from '../nodes';
import type {FileRequestI, FileRequestsI} from './fileRequests';

export interface SavedFilesI {
    end: () => void;
    save: (button: ElementNodeI, description: SavedFileDescriptionI) => void;
}

export function createSavedFiles(
    requests: FileRequestsI,
    sendEvent: (button: ElementNodeI, detail: FileEventDetailType) => void
): SavedFilesI {
    const runningRequests = new Map<ElementNodeI, FileRequestI>();

    return {
        end: () => {
            runningRequests.forEach((request) => request.cancel());

            runningRequests.clear();
        },
        save: (button, description) => {
            if (runningRequests.has(button)) {
                return;
            }

            const request = requests.start({...description, kind: 'saveFile'}, (answer) => {
                if (answer.kind === 'fileReady') {
                    runningRequests.delete(button);

                    sendEvent(button, {state: 'ready'});
                } else if (answer.kind === 'fileFailed') {
                    const {canRetry, message} = answer;

                    runningRequests.delete(button);

                    sendEvent(button, {canRetry, message, state: 'failed'});
                }
            });

            runningRequests.set(button, request);

            sendEvent(button, {state: 'busy'});
        },
    };
}
