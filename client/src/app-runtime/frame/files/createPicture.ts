import {type PictureSizeI, toTargetSize} from '../../shared/pictureSize';
import {createIcon} from './createIcon';
import {createPictureDecoder} from './pictureDecoder';
import {type DrawingI, createPictureMemory} from './pictureMemory';

import type {PictureDescriptionI, PictureSizeType} from '../../worker/protocol';
import type {DomFunctionsType} from '../domFunctions';
import type {FileRequestsI, NewFileRequestType} from './fileRequests';

export interface IconDescriptionI {
    alt?: undefined;
    fileId?: undefined;
    size: PictureSizeType;
}

export type ShownDescriptionType = IconDescriptionI | PictureDescriptionI;

export type LoadPictureType = (receive: ReceivePictureType) => () => void;

export type ReceivePictureType = (bitmap?: ImageBitmap, failure?: FailureI) => boolean | void;

export interface PictureI {
    hide: () => void;
    remove: () => void;
    show: (description: ShownDescriptionType, hasPlace?: boolean) => void;
}

export interface PicturesI {
    create: (container: HTMLElement) => PictureI;
    end: () => void;
}

interface FailureI {
    canRetry: boolean;
    message: string;
}

interface PictureSourceI {
    alt?: string;
    className: string;
    enter?: () => void;
    isSmall: boolean;
    key?: string;
    leave?: () => void;
    load: LoadPictureType;
    maximumSide: number;
}

interface PictureControlsI extends PictureI {
    askAgain: () => void;
    askWhenRoom: (room: number) => number;
    getFailedAt: () => number | undefined;
    offerRoom: () => void;
    setInView: (isInView: boolean) => void;
    setNear: (isNear: boolean) => void;
}

const DRAWING_SIDES: Record<PictureSizeType, number> = {large: 1280, medium: 320, small: 128};
const BYTES_PER_PIXEL = 4;
const FAILED_MESSAGE = 'The picture could not be loaded';
const ICON_SIDES: Record<PictureSizeType, number> = {large: 256, medium: 128, small: 64};
const MAXIMUM_REMEMBERED_FAILURES = 500;
const MINIMUM_RATIO = 0.01;
const REPEAT_TIME = 60_000;
const SHARE_OF_ROOM = 0.25;
const SIDE_PARTS = [1, 2, 4];
const SMALLEST_SIDE_PART = 4;
const VIEW_MARGIN = '200px';

export function createPictures(dom: DomFunctionsType, requests: FileRequestsI): PicturesI {
    const decode = createPictureDecoder(dom);
    const finalFailures = new Map<string, {failure: FailureI; time: number}>();
    const icon = createIcon(dom, (receive) => load({kind: 'loadIcon'}, ICON_SIDES.large, receive));
    const memory = createPictureMemory(dom);
    const observers = [
        observe(VIEW_MARGIN, (picture, isNear) => picture.setNear(isNear)),
        observe('0px', (picture, isInView) => picture.setInView(isInView)),
    ];
    const pictures = new Map<Element, PictureControlsI>();

    let isRoomChecked = true;
    let timeoutId: ReturnType<typeof setTimeout> | undefined;

    return {
        create,
        end: () => {
            clearTimeout(timeoutId);

            pictures.forEach((picture) => picture.remove());

            finalFailures.clear();
            memory.clear();
        },
    };

    function askFailedLater() {
        timeoutId ??= setTimeout(() => {
            timeoutId = undefined;

            let oldestPicture: PictureControlsI | undefined;
            let oldestTime = Infinity;

            for (const picture of pictures.values()) {
                const failedAt = picture.getFailedAt() ?? Infinity;

                if (failedAt < oldestTime) {
                    oldestPicture = picture;
                    oldestTime = failedAt;
                }
            }

            if (oldestPicture) {
                askFailedLater();

                oldestPicture.askAgain();
            }
        }, REPEAT_TIME);
    }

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
        let drawing: DrawingI | undefined;
        let failure: FailureI | undefined;
        let isInView = false;
        let isNear = false;
        let isObserved = false;
        let missingBytes = 0;
        let source: PictureSourceI | undefined;
        let stopLoading: (() => void) | undefined;

        dom.setAttribute(box, 'class', 'picture-box');

        dom.insertBefore(box, boxText, null);

        const controls: PictureControlsI = {
            askAgain: () => {
                if (failure?.canRetry && performance.now() - askedAt >= REPEAT_TIME) {
                    loadSource();
                }
            },
            askWhenRoom: (room) => {
                const neededBytes = missingBytes;

                if (neededBytes === 0 || neededBytes > room) {
                    return 0;
                }

                missingBytes = 0;

                loadSource();

                return neededBytes;
            },
            getFailedAt: () => (failure?.canRetry && isNear && !stopLoading ? askedAt : undefined),
            hide,
            offerRoom: () => {
                if (isNear && drawing && !isInView) {
                    memory.hide(drawing);
                }
            },
            remove: () => {
                hide();

                pictures.delete(container);
            },
            setInView: (nextIsInView) => {
                isInView = nextIsInView && isObserved;

                if (isInView && drawing) {
                    memory.show(drawing);
                } else if (isInView && missingBytes > 0) {
                    missingBytes = 0;

                    loadSource();
                }
            },
            setNear: (nextIsNear) => {
                if (!isObserved || isNear === nextIsNear) {
                    return;
                }

                isNear = nextIsNear;

                if (isNear && drawing) {
                    memory.show(drawing);
                } else if (isNear) {
                    loadSource();
                } else {
                    leaveView();
                }
            },
            show: (description, hasPlace = true) => {
                const nextSource = toSource(description, hasPlace);

                const {className, key} = nextSource;

                dom.setAttribute(container, 'class', className);

                if (key !== source?.key) {
                    if (key !== undefined) {
                        nextSource.enter?.();
                    }

                    forget();

                    if (key !== undefined) {
                        drawing = memory.take(key, loseDrawing);
                        isObserved = true;

                        observers.forEach((observer) => dom.observeView(observer, container));
                    }
                }

                source = nextSource;

                draw();
            },
        };

        pictures.set(container, controls);

        return controls;

        function draw() {
            if (!source) {
                return;
            }

            const {alt, isSmall, key} = source;

            const nextContent = drawing?.canvas ?? (alt === undefined ? undefined : box);

            if (content !== nextContent) {
                removeContent();

                content = nextContent;

                if (content) {
                    dom.insertBefore(container, content, null);
                }
            }

            if (alt === undefined || !content) {
                return;
            }

            const texts = [failure?.message, alt].filter(Boolean);

            const isShort = failure !== undefined && isSmall;
            const isText = !drawing && (failure !== undefined || key === undefined || missingBytes > 0);

            const text = texts.join('\n');

            if (isText) {
                dom.setAttribute(box, 'title', text);
            } else {
                dom.removeAttribute(box, 'title');
            }

            if (isText && !isShort) {
                dom.removeAttribute(box, 'aria-label');
                dom.removeAttribute(box, 'role');
            } else {
                dom.setAttribute(content, 'aria-label', texts.join('. '));
                dom.setAttribute(content, 'role', 'img');
            }

            dom.textData.write(boxText, isText ? (isShort ? alt : text) : '');
        }

        function drawBitmap(bitmap: ImageBitmap, loadedKey: string, maximumSide: number) {
            const drawingSize = findDrawingSize(bitmap, maximumSide);

            if (!drawingSize) {
                failure = undefined;
                missingBytes = getByteCount(toTargetSize(bitmap, maximumSide / SMALLEST_SIDE_PART));

                draw();

                return;
            }

            const {height, width} = drawingSize;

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

            const byteCount = getByteCount(drawingSize);

            const isFullSize = byteCount === getByteCount(toTargetSize(bitmap, maximumSide));

            drawing = {byteCount, canvas, key: isFullSize ? loadedKey : undefined, onDrop: loseDrawing};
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

            if (failure.canRetry) {
                askFailedLater();
            }
        }

        function findDrawingSize(bitmap: ImageBitmap, maximumSide: number) {
            const drawingSize = findSizeWithRoom(bitmap, maximumSide);

            if (drawingSize || !isInView) {
                return drawingSize;
            }

            pictures.forEach((picture) => picture.offerRoom());

            return findSizeWithRoom(bitmap, maximumSide);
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
                isInView = false;
                isNear = false;
                isObserved = false;

                observers.forEach((observer) => dom.unobserveView(observer, container));

                source?.leave?.();
            }

            failure = undefined;
        }

        function hide() {
            forget();

            source = undefined;

            removeContent();
        }

        function leaveView() {
            stop();

            if (drawing) {
                memory.hide(drawing);

                checkRoomLater();
            } else if (failure) {
                finalFailures.delete(source!.key!);

                failure = undefined;

                draw();
            }
        }

        function loadSource() {
            const {key, maximumSide} = source ?? {};

            if (key === undefined || !isNear || drawing || stopLoading || failure?.canRetry === false) {
                return;
            }

            const rememberedFailure = readFinalFailure(key);

            if (rememberedFailure) {
                fail(rememberedFailure);

                return;
            }

            askedAt = performance.now();

            stopLoading = source!.load((bitmap, nextFailure) => {
                stopLoading = undefined;

                if (bitmap) {
                    tryToDraw(bitmap, key, maximumSide!);
                } else {
                    endLoading(key, nextFailure!);
                }
            });
        }

        function loseDrawing() {
            removeContent();

            missingBytes = isNear ? drawing!.byteCount : 0;
            drawing = undefined;

            draw();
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

        function tryToDraw(bitmap: ImageBitmap, loadedKey: string, maximumSide: number) {
            try {
                drawBitmap(bitmap, loadedKey, maximumSide);
            } catch {
                fail({canRetry: true, message: FAILED_MESSAGE});
            }
        }
    }

    function findSizeWithRoom(bitmap: ImageBitmap, maximumSide: number) {
        return SIDE_PARTS.map((sidePart) => toTargetSize(bitmap, maximumSide / sidePart)).find((size, index) =>
            memory.makeRoom(getByteCount(size), SIDE_PARTS[index] === SMALLEST_SIDE_PART ? 1 : SHARE_OF_ROOM)
        );
    }

    function load(request: NewFileRequestType, maximumSide: number, receive: ReceivePictureType) {
        let {cancel} = requests.start(request, (answer) => {
            if (answer.kind === 'fileFailed') {
                receive(undefined, {canRetry: answer.canRetry, message: answer.message});
            } else if (answer.kind === 'pictureLoaded') {
                cancel = decode(answer, maximumSide, (bitmap, isLate) =>
                    receive(bitmap, {canRetry: isLate, message: FAILED_MESSAGE})
                );
            }
        });

        return () => cancel();
    }

    function observe(rootMargin: string, setState: (picture: PictureControlsI, isIntersecting: boolean) => void) {
        return dom.createViewObserver((entries) => receiveEntries(entries, setState), {
            root: document,
            rootMargin,
            threshold: [0, MINIMUM_RATIO],
        });
    }

    function readFinalFailure(key: string) {
        const finalFailure = finalFailures.get(key);

        return finalFailure && performance.now() - finalFailure.time < REPEAT_TIME ? finalFailure.failure : undefined;
    }

    function receiveEntries(
        entries: IntersectionObserverEntry[],
        setState: (picture: PictureControlsI, isIntersecting: boolean) => void
    ) {
        const states = new Map(
            entries.map(({intersectionRatio, isIntersecting, target}) => [
                target,
                isIntersecting && intersectionRatio >= MINIMUM_RATIO,
            ])
        );

        for (const isEntering of [false, true]) {
            for (const [element, isIntersecting] of states) {
                const picture = pictures.get(element);

                if (picture && isIntersecting === isEntering) {
                    setState(picture, isIntersecting);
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

    function toSource(description: ShownDescriptionType, hasPlace: boolean): PictureSourceI {
        const {size} = description;

        const isSmall = size === 'small';

        if (description.alt === undefined) {
            return {
                ...icon,
                className: `icon icon-${size}`,
                isSmall,
                key: hasPlace ? `icon-${size}` : undefined,
                maximumSide: ICON_SIDES[size],
            };
        }

        const {alt, column, rowId, tableKey} = description;

        const maximumSide = DRAWING_SIDES[size];

        return {
            alt,
            className: `picture picture-${size}`,
            isSmall,
            key: hasPlace ? toKey(description) : undefined,
            load: (receive) => load({column, kind: 'loadPicture', rowId, tableKey}, maximumSide, receive),
            maximumSide,
        };
    }
}

function getByteCount({height, width}: PictureSizeI) {
    return height * width * BYTES_PER_PIXEL;
}

function toKey({column, fileId, rowId, size, tableKey}: PictureDescriptionI) {
    return fileId === null ? undefined : JSON.stringify([tableKey, rowId, column, fileId, size]);
}
