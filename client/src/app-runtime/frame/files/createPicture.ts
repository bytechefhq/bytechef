import {createPictureDecoder, toDrawingSize} from './pictureDecoder';
import {type DrawingI, createPictureMemory} from './pictureMemory';

import type {PictureDescriptionI, PictureSizeType} from '../../worker/protocol';
import type {DomFunctionsType} from '../domFunctions';
import type {FileAnswerType} from '../frameProtocol';
import type {FileRequestsI} from './fileRequests';

export interface PictureI {
    hide: () => void;
    remove: () => void;
    show: (description: PictureDescriptionI) => void;
}

export interface PicturesI {
    create: (container: HTMLElement) => PictureI;
    end: () => void;
}

interface FailureI {
    canRetry: boolean;
    message: string;
}

interface PictureControlsI extends PictureI {
    askAgain: () => void;
    askWhenRoom: (room: number) => number;
    setNear: (isNear: boolean) => void;
}

const DRAWING_SIDES: Record<PictureSizeType, number> = {large: 1280, medium: 320, small: 128};
const BYTES_PER_PIXEL = 4;
const FAILED_MESSAGE = 'The picture could not be loaded';
const MAXIMUM_REMEMBERED_FAILURES = 500;
const MINIMUM_NEAR_RATIO = 0.01;
const REPEAT_TIME = 60_000;
const VIEW_MARGIN = '200px';

export function createPictures(dom: DomFunctionsType, requests: FileRequestsI): PicturesI {
    const decode = createPictureDecoder(dom);
    const finalFailures = new Map<string, {failure: FailureI; time: number}>();
    const memory = createPictureMemory(dom);
    const observer = dom.createViewObserver(receiveEntries, {
        root: document,
        rootMargin: VIEW_MARGIN,
        threshold: [0, MINIMUM_NEAR_RATIO],
    });
    const pictures = new Map<Element, PictureControlsI>();

    let isRoomChecked = true;

    return {
        create,
        end: () => {
            pictures.forEach((picture) => picture.remove());

            finalFailures.clear();
            memory.clear();
        },
    };

    function checkRoomLater() {
        if (isRoomChecked) {
            isRoomChecked = false;

            queueMicrotask(() => {
                isRoomChecked = true;

                let room = memory.getRoom();

                for (const picture of pictures.values()) {
                    room -= picture.askWhenRoom(room);
                }
            });
        }
    }

    function create(container: HTMLElement): PictureI {
        const box = dom.createElement(document, 'div');
        const boxText = dom.createTextNode(document, '');

        let askedAt = -Infinity;
        let content: HTMLElement | undefined;
        let description: PictureDescriptionI | undefined;
        let drawing: DrawingI | undefined;
        let failure: FailureI | undefined;
        let isNear = false;
        let isObserved = false;
        let key: string | undefined;
        let missingBytes = 0;
        let stopLoading: (() => void) | undefined;

        dom.setAttribute(box, 'class', 'picture-box');

        dom.insertBefore(box, boxText, null);

        const controls: PictureControlsI = {
            askAgain: () => {
                if (failure?.canRetry && performance.now() - askedAt >= REPEAT_TIME) {
                    load();
                }
            },
            askWhenRoom: (room) => {
                const neededBytes = missingBytes;

                if (neededBytes === 0 || neededBytes > room) {
                    return 0;
                }

                missingBytes = 0;

                load();

                return neededBytes;
            },
            hide,
            remove: () => {
                hide();

                pictures.delete(container);
            },
            setNear: (nextIsNear) => {
                if (isNear === nextIsNear) {
                    return;
                }

                isNear = nextIsNear;

                if (isNear && drawing) {
                    memory.show(drawing);
                } else if (isNear) {
                    load();
                } else {
                    leaveView();
                }
            },
            show: (nextDescription) => {
                const nextKey = toKey(nextDescription);

                description = nextDescription;

                dom.setAttribute(container, 'class', `picture picture-${nextDescription.size}`);

                if (nextKey !== key) {
                    forget();

                    key = nextKey;

                    if (key !== undefined) {
                        drawing = memory.take(key, loseDrawing);
                        isObserved = true;

                        dom.observeView(observer, container);
                    }
                }

                draw();
            },
        };

        pictures.set(container, controls);

        return controls;

        function draw() {
            if (!description) {
                return;
            }

            const {alt} = description;

            const nextContent = drawing?.canvas ?? box;

            if (content !== nextContent) {
                removeContent();

                content = nextContent;

                dom.insertBefore(container, content, null);
            }

            const text = failure ? [failure.message, alt].filter(Boolean).join('\n') : alt;

            const isText = !drawing && (failure !== undefined || key === undefined);

            if (isText) {
                dom.removeAttribute(box, 'aria-label');
                dom.removeAttribute(box, 'role');
                dom.setAttribute(box, 'title', text);
            } else {
                dom.removeAttribute(box, 'title');
                dom.setAttribute(nextContent, 'aria-label', alt);
                dom.setAttribute(nextContent, 'role', 'img');
            }

            dom.textData.write(boxText, isText ? text : '');
        }

        function drawBitmap(bitmap: ImageBitmap, loadedKey: string, maximumSide: number) {
            const {height, width} = toDrawingSize(bitmap, maximumSide);

            const byteCount = height * width * BYTES_PER_PIXEL;

            if (!memory.makeRoom(byteCount)) {
                missingBytes = byteCount;

                return;
            }

            const canvas = dom.createElement(document, 'canvas');

            dom.canvasHeight.write(canvas, height);
            dom.canvasWidth.write(canvas, width);

            const context = dom.getContext(canvas, '2d');

            if (!context) {
                fail({canRetry: true, message: FAILED_MESSAGE});

                return;
            }

            context.imageSmoothingQuality = 'high';

            dom.drawImage(context, bitmap, 0, 0, width, height);
            dom.setAttribute(canvas, 'class', 'picture-drawing');

            drawing = {byteCount, canvas, key: loadedKey, onDrop: loseDrawing};
            failure = undefined;

            memory.add(drawing);

            draw();

            for (const picture of pictures.values()) {
                picture.askAgain();
            }
        }

        function fail(nextFailure: FailureI) {
            failure = nextFailure;

            draw();
        }

        function forget() {
            stop();

            if (drawing) {
                removeContent();

                drawing.onDrop = undefined;

                memory.hide(drawing);

                drawing = undefined;

                checkRoomLater();
            }

            if (isObserved) {
                isNear = false;
                isObserved = false;

                dom.unobserveView(observer, container);
            }

            failure = undefined;
            key = undefined;
        }

        function hide() {
            forget();

            description = undefined;

            removeContent();
        }

        function leaveView() {
            stop();

            if (drawing) {
                memory.hide(drawing);

                checkRoomLater();
            } else if (failure?.canRetry) {
                failure = undefined;

                draw();
            }
        }

        function load() {
            if (!description || key === undefined || !isNear || drawing || stopLoading || failure?.canRetry === false) {
                return;
            }

            const rememberedFailure = readFinalFailure(key);

            if (rememberedFailure) {
                fail(rememberedFailure);

                return;
            }

            askedAt = performance.now();

            const {column, rowId, size, tableKey} = description;

            const {cancel} = requests.start(
                {column, kind: 'loadPicture', rowId, tableKey},
                createAnswerReceiver(key, size)
            );

            stopLoading = cancel;
        }

        function loseDrawing() {
            removeContent();

            drawing = undefined;

            draw();
        }

        function createAnswerReceiver(loadedKey: string, size: PictureSizeType) {
            return (answer: FileAnswerType) => {
                stopLoading = undefined;

                if (answer.kind === 'fileFailed') {
                    endLoading(loadedKey, {canRetry: answer.canRetry, message: answer.message});
                } else if (answer.kind === 'pictureLoaded') {
                    stopLoading = decode(answer, DRAWING_SIDES[size], (bitmap) => {
                        stopLoading = undefined;

                        if (bitmap) {
                            drawBitmap(bitmap, loadedKey, DRAWING_SIDES[size]);
                        } else {
                            endLoading(loadedKey, {canRetry: false, message: FAILED_MESSAGE});
                        }
                    });
                }
            };
        }

        function endLoading(loadedKey: string, nextFailure: FailureI) {
            if (!nextFailure.canRetry) {
                rememberFinalFailure(loadedKey, nextFailure);
            }

            fail(nextFailure);
        }

        function removeContent() {
            if (content) {
                dom.removeChild(container, content);

                content = undefined;
            }
        }

        function stop() {
            stopLoading?.();

            missingBytes = 0;
            stopLoading = undefined;
        }
    }

    function readFinalFailure(key: string) {
        const finalFailure = finalFailures.get(key);

        return finalFailure && performance.now() - finalFailure.time < REPEAT_TIME ? finalFailure.failure : undefined;
    }

    function receiveEntries(entries: IntersectionObserverEntry[]) {
        const nearElements = new Map(
            entries.map(({intersectionRatio, isIntersecting, target}) => [
                target,
                isIntersecting && intersectionRatio >= MINIMUM_NEAR_RATIO,
            ])
        );

        for (const isEntering of [false, true]) {
            for (const [element, isNear] of nearElements) {
                if (isNear === isEntering) {
                    pictures.get(element)?.setNear(isNear);
                }
            }
        }
    }

    function rememberFinalFailure(key: string, failure: FailureI) {
        finalFailures.delete(key);
        finalFailures.set(key, {failure, time: performance.now()});

        const [oldestKey] = finalFailures.keys();

        if (finalFailures.size > MAXIMUM_REMEMBERED_FAILURES) {
            finalFailures.delete(oldestKey);
        }
    }
}

function toKey({column, fileId, rowId, size, tableKey}: PictureDescriptionI) {
    return fileId === null ? undefined : JSON.stringify([tableKey, rowId, column, fileId, size]);
}
