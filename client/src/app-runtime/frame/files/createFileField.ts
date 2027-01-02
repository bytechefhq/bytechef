import {getBusyFileMessage, getFailedFileMessage} from '../../shared/fileMessages';
import {toIdentifier, toIdentifiers} from '../allowlist';
import {isPersonEvent} from '../personEvents';

import type {FileEventDetailType, FileFieldDescriptionI} from '../../worker/protocol';
import type {DomFunctionsType} from '../domFunctions';
import type {ChooseFileMessageI, FileAnswerType} from '../frameProtocol';
import type {FileRequestI, FileRequestsI} from './fileRequests';

export interface FileFieldI {
    focus: () => boolean;
    hide: () => void;
    isPending: () => boolean;
    remove: () => void;
    show: (description: FileFieldDescriptionI) => void;
}

interface FileFieldOptionsI {
    boxId: string;
    requests: FileRequestsI;
    sendEvent: (detail: FileEventDetailType) => void;
}

type ChosenFileType = Pick<ChooseFileMessageI, 'column' | 'file' | 'pictures' | 'tableKey'>;

type StateType = 'failed' | 'idle' | 'preparing' | 'sending';

const MAXIMUM_ATTEMPTS = 5;
const PICTURE_TYPES = 'image/jpeg,image/png,image/webp';

export function createFileField(
    dom: DomFunctionsType,
    container: HTMLElement,
    {boxId, requests, sendEvent}: FileFieldOptionsI
): FileFieldI {
    const box = dom.createElement(document, 'div');
    const boxText = dom.createTextNode(document, '');
    const input = dom.createElement(document, 'input');

    let attemptCount = 0;
    let attemptNumber: number | undefined;
    let choice = 0;
    let chosenFile: ChosenFileType | undefined;
    let description: FileFieldDescriptionI | undefined;
    let failureMessage = '';
    let percent = 0;
    let request: FileRequestI | undefined;
    let state: StateType = 'idle';

    dom.setAttribute(container, 'class', 'file-field');
    dom.setAttribute(box, 'aria-hidden', 'true');
    dom.setAttribute(box, 'class', 'file-field-box');
    dom.setAttribute(box, 'id', boxId);
    dom.setAttribute(input, 'class', 'file-field-input');
    dom.setAttribute(input, 'type', 'file');

    dom.insertBefore(box, boxText, null);

    dom.addEventListener(input, 'change', receiveChange);

    return {
        focus: () => [input, dom.parentNode.read(container)].some(takesFocus),
        hide: () => {
            cancel();

            if (description) {
                description = undefined;

                dom.removeChild(container, input);
                dom.removeChild(container, box);
            }
        },
        isPending: () => state !== 'idle',
        remove: () => {
            endRequest();

            chosenFile = undefined;
            description = undefined;
        },
        show: (nextDescription) => {
            if (!description) {
                dom.insertBefore(container, input, null);
                dom.insertBefore(container, box, null);
            }

            const {attempt, canceled} = nextDescription;

            const isNewAttempt = attempt > (attemptNumber ?? attempt);

            attemptNumber = Math.max(attemptNumber ?? 0, attempt);
            description = nextDescription;

            if (canceled >= choice && state !== 'idle') {
                cancel();
            } else if (isNewAttempt) {
                tryAgain();
            }

            draw();
        },
    };

    function cancel() {
        if (state === 'idle') {
            return;
        }

        endRequest();

        chosenFile = undefined;
        state = 'idle';

        draw();

        sendEvent({state: 'canceled'});
    }

    function draw() {
        if (!description) {
            return;
        }

        const {descriptionIds, hasValue, isDisabled, isInvalid, isPictures, labelId, labelText, required} = description;

        const attributes: [name: string, value: string | null | undefined][] = [
            ['accept', isPictures ? PICTURE_TYPES : null],
            ['aria-describedby', toIdentifiers(descriptionIds)],
            ['aria-invalid', isInvalid ? 'true' : null],
            ['aria-labelledby', `${toIdentifier(labelId)} ${boxId}`],
            ['disabled', isDisabled ? '' : null],
            ['required', required && !hasValue ? '' : null],
        ];

        for (const [name, value] of attributes) {
            if (typeof value === 'string') {
                dom.setAttribute(input, name, value);
            } else {
                dom.removeAttribute(input, name);
            }
        }

        dom.setCustomValidity(input, getValidityMessage(labelText));

        dom.textData.write(boxText, getBoxText(hasValue, isPictures));
    }

    function endRequest() {
        request?.cancel();

        request = undefined;
    }

    function getBoxText(hasValue: boolean, isPictures: boolean) {
        if (state === 'preparing') {
            return 'Getting ready\u2026';
        }

        if (state === 'sending') {
            return `Uploading ${percent}%`;
        }

        if (hasValue) {
            return 'Choose another file';
        }

        return isPictures ? 'Choose a picture' : 'Choose a file';
    }

    function getValidityMessage(labelText: string) {
        if (state === 'idle') {
            return '';
        }

        return state === 'failed'
            ? getFailedFileMessage(labelText, Boolean(chosenFile))
            : getBusyFileMessage(labelText);
    }

    function receiveAnswer(answer: FileAnswerType) {
        if (answer.kind === 'fileProgress') {
            receiveProgress(answer.percent, answer.state);
        } else if (answer.kind === 'fileUploaded') {
            finish('idle');

            chosenFile = undefined;

            sendEvent({state: 'uploaded', upload: answer.upload});
        } else if (answer.kind === 'fileFailed') {
            const canRetry = answer.canRetry && attemptCount < MAXIMUM_ATTEMPTS;

            if (!canRetry) {
                chosenFile = undefined;
            }

            failureMessage = answer.message;

            finish('failed');

            sendEvent({canRetry, message: failureMessage, state: 'failed'});
        }
    }

    function finish(nextState: 'failed' | 'idle') {
        request = undefined;
        state = nextState;

        draw();
    }

    function receiveChange(event: Event) {
        const files = dom.files.read(input);

        const file = files?.length === 1 ? files[0] : undefined;

        dom.fieldValues.get('input')!.write(input, '');

        if (!description || !file || !isPersonEvent(event) || dom.matches(input, ':disabled')) {
            return;
        }

        const {column, isPictures, tableKey} = description;

        attemptCount = 0;
        choice++;
        chosenFile = {column, file, pictures: isPictures, tableKey};

        sendFile(chosenFile);

        draw();
    }

    function receiveProgress(nextPercent: number, nextState: 'preparing' | 'sending') {
        const isNewState = state !== nextState;

        percent = nextPercent;
        state = nextState;

        draw();

        if (isNewState && chosenFile) {
            sendEvent({choice, name: chosenFile.file.name, state});
        }
    }

    function sendFile(sentFile: ChosenFileType) {
        endRequest();

        state = 'preparing';

        request = requests.start({...sentFile, kind: 'chooseFile'}, receiveAnswer);

        sendEvent({choice, name: sentFile.file.name, state});
    }

    function takesFocus(element: Node | null) {
        if (!element) {
            return false;
        }

        dom.focus(element, {preventScroll: true});

        return dom.matches(element, ':focus');
    }

    function tryAgain() {
        if (state === 'idle') {
            sendEvent({state: 'canceled'});
        } else if (state === 'failed' && chosenFile) {
            attemptCount++;

            sendFile(chosenFile);
        } else if (state === 'failed') {
            sendEvent({canRetry: false, message: failureMessage, state});
        }
    }
}
