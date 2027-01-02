import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {describePicture, installTestPictures, settle} from './testPictures';
import {createTestRenderer} from './testRenderer';

import type {FileAnswerType} from '../frameProtocol';

const INVALID_MESSAGE = 'The size of the app icon is not valid.';
const TOO_MANY_MESSAGE = 'The app shows too many pictures at once.';

const KILOBYTE = 1024;
const MINUTE = 60_000;

describe('the icon of the app', () => {
    let view: ReturnType<typeof installTestPictures>;

    beforeEach(() => {
        vi.useFakeTimers({toFake: ['clearTimeout', 'performance', 'setTimeout']});

        view = installTestPictures();
    });

    afterEach(() => {
        vi.restoreAllMocks();
        vi.unstubAllGlobals();
        vi.useRealTimers();

        document.body.replaceChildren();
    });

    const createFrame = () => {
        const frame = createTestRenderer();

        const answer = (requestId: number, content: Record<string, unknown>) => {
            frame.fileRequests.receive({...content, requestId, version: 1} as unknown as FileAnswerType);

            return settle();
        };

        return {
            ...frame,
            drawIcon: (icon: unknown = 'small', nodeId = 1) => frame.drawElement('appicon', {icon}, nodeId),
            drawIcons: (count: number, icon = 'small') => {
                frame.draw(
                    Array.from({length: count}, (_, index) => index + 1).flatMap((nodeId) => [
                        ['create', nodeId, 'appicon'],
                        ['attributes', nodeId, {icon}],
                        ['append', 0, nodeId],
                    ])
                );

                return [...frame.root.children] as HTMLElement[];
            },
            fail: (requestId: number, canRetry: boolean) =>
                answer(requestId, {canRetry, kind: 'fileFailed', message: 'Refused'}),
            getErrorTexts: () => frame.getErrors().map(({message}) => message),
            getRequests: () => frame.fileMessages.map(({kind, requestId}) => [kind, requestId]),
            load: (requestId: number, width = 256, height = 256) => {
                view.settings.bitmapSize = {height, width};

                return answer(requestId, {
                    bytes: new ArrayBuffer(3),
                    height,
                    kind: 'pictureLoaded',
                    type: 'image/png',
                    width,
                });
            },
        };
    };

    const getCanvas = (container: HTMLElement) => container.querySelector('canvas');

    describe('description', () => {
        it('keeps its place free while it loads, then draws a canvas, hidden from screen readers', async () => {
            const {drawIcon, fileMessages, load, messages} = createFrame();

            const container = drawIcon();

            const expectContainer = () => {
                expect(container.className).toBe('icon icon-small');
                expect(container.getAttributeNames().sort()).toEqual(['aria-hidden', 'class']);
                expect(container).toHaveAttribute('aria-hidden', 'true');
            };

            expectContainer();
            expect(container).toBeEmptyDOMElement();
            expect(fileMessages).toEqual([]);

            view.see(container);

            expect(fileMessages).toEqual([{kind: 'loadIcon', requestId: 0, version: 1}]);
            expect(container).toBeEmptyDOMElement();

            await load(0);

            expectContainer();
            expect(container.childNodes).toHaveLength(1);
            expect(getCanvas(container)!.getAttributeNames().sort()).toEqual(['class', 'height', 'width']);
            expect(messages).toEqual([]);
        });

        it.each([
            ['nothing', undefined],
            ['an unknown size', 'huge'],
            ['a size of every object', 'constructor'],
            ['a number', 32],
            ['a list', ['small']],
            ['a description', '{"size":"small"}'],
        ])('reports %s once, shows nothing and asks for nothing', (_, icon) => {
            const {draw, drawElement, fileMessages, getErrorTexts} = createFrame();

            const container = drawElement('appicon', {icon});

            draw([['attributes', 1, {icon}]]);

            view.see(container);

            expect(container).toBeEmptyDOMElement();
            expect(container.className).toBe('');
            expect(fileMessages).toEqual([]);
            expect(getErrorTexts()).toEqual([INVALID_MESSAGE]);
        });

        it('takes a drawn icon away when the next size is wrong', async () => {
            const {draw, drawIcon, load} = createFrame();

            const container = drawIcon();

            view.see(container);

            await load(0);

            draw([['attributes', 1, {icon: 'huge'}]]);

            expect(container).toBeEmptyDOMElement();
            expect(view.isObserved(container)).toBe(false);
            expect(view.bitmaps[0].bitmap.isClosed).toBe(true);
        });

        it('takes no other attribute, no child and no place in a text', () => {
            const {draw, drawElement, getErrorTexts, root} = createFrame();

            const container = drawElement('appicon', {
                alt: 'Logo',
                'aria-hidden': 'false',
                className: 'app-dialog',
                icon: 'small',
                picture: describePicture(),
                src: 'https://example.com/a.png',
                style: {width: 5000},
            });

            draw([
                ['create', 2, 'p'],
                ['append', 1, 2],
            ]);

            for (const [index, tag] of ['select', 'option', 'textarea'].entries()) {
                draw([
                    ['create', index + 10, tag],
                    ['append', index + 10, 1],
                ]);
            }

            expect(container.parentElement).toBe(root);
            expect(container.className).toBe('icon icon-small');
            expect(container).toHaveAttribute('aria-hidden', 'true');
            expect(container.getAttributeNames()).toHaveLength(2);
            expect(getErrorTexts()).toEqual([
                ...['alt', 'aria-hidden', 'className', 'picture', 'src', 'style'].map(
                    (name) => `The attribute '${name}' is not available in an app icon.`
                ),
                'An app icon cannot have children.',
                "An app icon cannot be inside the element 'select'.",
                "An app icon cannot be inside the element 'option'.",
                "An app icon cannot be inside the element 'textarea'.",
            ]);
        });

        it('shares the 500 places with the pictures and gets one when it is free', async () => {
            const {draw, drawElement, drawIcon, drawIcons, fileMessages, getBudgets, getErrorTexts, load} =
                createFrame();

            const containers = drawIcons(499);

            const picture = drawElement('picture', {picture: describePicture()}, 500);

            const lateContainer = drawIcon('large', 501);

            view.see(...containers, picture, lateContainer);

            await load(0);

            expect(fileMessages.map(({kind}) => kind)).toEqual(['loadIcon', 'loadPicture']);
            expect(containers.every(getCanvas)).toBe(true);
            expect(lateContainer).toBeEmptyDOMElement();
            expect(lateContainer.className).toBe('icon icon-large');
            expect(getErrorTexts()).toEqual([TOO_MANY_MESSAGE]);

            draw([['remove', 500]]);

            view.see(lateContainer);

            await settle();

            expect(getCanvas(lateContainer)).not.toBeNull();
            expect(getErrorTexts()).toHaveLength(1);
            expect(getBudgets()).toEqual([]);
        });
    });

    describe('drawing', () => {
        it.each([
            ['small', 512, 512, 64, 64],
            ['medium', 512, 256, 128, 64],
            ['large', 200, 400, 128, 256],
            ['large', 512, 512, 256, 256],
            ['large', 48, 48, 48, 48],
        ])('draws a %s icon of %i x %i with %i x %i pixels', async (size, width, height, drawnWidth, drawnHeight) => {
            const {drawIcon, load} = createFrame();

            view.see(drawIcon(size));

            await load(0, width, height);

            expect(view.drawings).toMatchObject([{height: drawnHeight, isClosed: false, width: drawnWidth}]);
        });

        it('decodes the icon for the largest size, whatever size is shown first', async () => {
            const {drawIcon, load} = createFrame();

            view.see(drawIcon('small'));

            await load(0, 512, 512);

            expect(view.bitmaps[0].options).toEqual({resizeQuality: 'high', resizeWidth: 256});
        });
    });

    describe('sharing', () => {
        it('needs one message, one decoding and little memory for 500 icons', async () => {
            const {drawIcons, fileMessages, load} = createFrame();

            const containers = drawIcons(500);

            view.see(...containers);

            await load(0);

            expect(fileMessages).toHaveLength(1);
            expect(view.bitmaps).toHaveLength(1);
            expect(containers.every(getCanvas)).toBe(true);
            expect(new Set(containers.map(getCanvas)).size).toBe(500);

            const drawnBytes = view.drawings.reduce((sum, {height, width}) => sum + height * width * 4, 0);

            expect(drawnBytes).toBe(500 * 64 * 64 * 4);
        });

        it('keeps 499 large icons and a picture within the memory for drawings', async () => {
            const {draw, drawElement, drawIcons, fileMessages, load, messages} = createFrame();

            const containers = drawIcons(499, 'large');

            const picture = drawElement('picture', {picture: describePicture()}, 500);

            const getDrawnBytes = () => {
                const canvases = new Set(view.drawings.map(({canvas}) => canvas));

                return [...canvases].reduce(
                    (sum, {height, width}) => sum + (height > 0 ? Math.max(height * width * 4, 16 * KILOBYTE) : 0),
                    0
                );
            };

            const expectIconsWithinMemory = () => {
                expect(getDrawnBytes()).toBeLessThanOrEqual(64 * KILOBYTE * KILOBYTE);
                expect(containers.map(({textContent}) => textContent).join('')).toBe('');
                expect(messages).toEqual([]);
            };

            view.see(...containers, picture);

            await load(0, 512, 512);
            await load(1, 512, 512);

            const emptyContainers = containers.filter((container) => !getCanvas(container));

            expectIconsWithinMemory();
            expect(getCanvas(containers[0])!.width).toBe(256);
            expect(getDrawnBytes()).toBeGreaterThan(63 * KILOBYTE * KILOBYTE);
            expect(emptyContainers.length).toBeGreaterThan(100);
            expect(containers.slice(0, 200).every(getCanvas)).toBe(true);

            draw(Array.from({length: 250}, (_, index) => ['remove', index + 1]));

            await settle();

            expectIconsWithinMemory();
            expect(emptyContainers.filter((container) => !getCanvas(container))).toEqual([]);
            expect(fileMessages.map(({kind}) => kind)).toEqual(['loadIcon', 'loadPicture', 'loadPicture']);

            await load(2, 512, 512);

            expectIconsWithinMemory();
            expect(getCanvas(picture)).not.toBeNull();
        });

        it('gives the icon to elements of each size that come later', async () => {
            const {drawIcon, fileMessages, load} = createFrame();

            view.see(drawIcon());

            await load(0);

            const containers = ['small', 'medium', 'large'].map((size, index) => drawIcon(size, index + 2));

            view.see(...containers);

            expect(containers.some(getCanvas)).toBe(false);

            await settle();

            expect(containers.map((container) => getCanvas(container)!.width)).toEqual([64, 128, 256]);
            expect(fileMessages).toHaveLength(1);
            expect(view.bitmaps).toHaveLength(1);
        });

        it('goes on loading for the others when the one that asked first is gone', async () => {
            const {draw, drawIcons, fileMessages, load} = createFrame();

            const containers = drawIcons(3);

            view.see(...containers);

            draw([['remove', 1]]);

            view.leave(containers[1]);

            await load(0);

            expect(containers.map((container) => getCanvas(container) !== null)).toEqual([false, false, true]);

            view.see(containers[1]);

            await settle();

            expect(getCanvas(containers[1])).not.toBeNull();
            expect(fileMessages).toHaveLength(1);
        });

        it('keeps the icon while one element is left, also out of view, and releases it with the last', async () => {
            const {draw, drawIcon, fileMessages, load} = createFrame();

            const containers = [drawIcon('small', 1), drawIcon('medium', 2)];

            view.see(...containers);

            await load(0);

            const [{bitmap}] = view.bitmaps;

            draw([['remove', 1]]);

            view.leave(containers[1]);

            expect(bitmap.isClosed).toBe(false);

            draw([['remove', 2]]);

            expect(bitmap.isClosed).toBe(true);

            const container = drawIcon('large', 3);

            view.see(container);

            expect(fileMessages).toHaveLength(2);

            await load(1);

            expect(getCanvas(container)).not.toBeNull();
        });

        it('changes the size of the only icon without another message', async () => {
            const {draw, drawIcon, fileMessages, load} = createFrame();

            const container = drawIcon();

            view.see(container);

            await load(0);

            draw([['attributes', 1, {icon: 'large'}]]);

            expect(container).toBeEmptyDOMElement();
            expect(container.className).toBe('icon icon-large');

            view.see(container);

            await settle();

            expect(getCanvas(container)!.width).toBe(256);
            expect(fileMessages).toHaveLength(1);
        });

        it.each(['removed', 'ended'])('cancels the message when all are %s before the answer', async (state) => {
            const {draw, drawIcons, getRequests, load, renderer} = createFrame();

            view.see(...drawIcons(2));

            if (state === 'ended') {
                renderer.end();
            } else {
                draw([
                    ['remove', 1],
                    ['remove', 2],
                ]);
            }

            await load(0);

            expect(getRequests()).toEqual([
                ['loadIcon', 0],
                ['cancelFile', 0],
            ]);
            expect(view.bitmaps).toEqual([]);
        });

        it.each(['before', 'after'])('closes the decoded icon when the app ends %s it is drawn', async (time) => {
            const {drawIcons, load, renderer} = createFrame();

            view.settings.isHeld = time === 'before';

            view.see(...drawIcons(2));

            await load(0);

            renderer.end();

            view.bitmaps[0].finish();

            await settle();

            expect(view.bitmaps[0].bitmap.isClosed).toBe(true);
            expect(view.drawings).toHaveLength(time === 'before' ? 0 : 2);
        });

        it('draws nothing when it was released just after an element asked for the decoded icon', async () => {
            const {draw, drawIcon, load} = createFrame();

            view.see(drawIcon());

            await load(0);

            view.see(drawIcon('large', 2));

            draw([
                ['remove', 1],
                ['remove', 2],
            ]);

            await settle();

            expect(view.drawings).toHaveLength(1);
            expect(vi.getTimerCount()).toBe(0);
        });
    });

    describe('failures', () => {
        it.each([true, false])('show nothing and report nothing, with canRetry %s', async (canRetry) => {
            const {drawIcons, fail, messages} = createFrame();

            const containers = drawIcons(2, 'large');

            view.see(...containers);

            await fail(0, canRetry);

            for (const container of containers) {
                expect(container).toBeEmptyDOMElement();
                expect(container.className).toBe('icon icon-large');
                expect(container.getAttributeNames()).toHaveLength(2);
            }

            expect(messages).toEqual([]);
        });

        it('shows nothing when the icon cannot be decoded and does not ask again', async () => {
            const {drawIcon, fileMessages, load, messages} = createFrame();

            view.settings.isBroken = true;

            const container = drawIcon();

            view.see(container);

            await load(0);

            vi.advanceTimersByTime(5 * MINUTE);

            expect(container).toBeEmptyDOMElement();
            expect(fileMessages).toHaveLength(1);
            expect(messages).toEqual([]);
        });

        it('asks once a minute for all 500 and draws them all after a success', async () => {
            const {drawIcons, fail, fileMessages, load} = createFrame();

            const containers = drawIcons(500);

            view.see(...containers);

            await fail(0, true);

            vi.advanceTimersByTime(MINUTE);

            expect(fileMessages).toHaveLength(2);

            await fail(1, true);

            vi.advanceTimersByTime(MINUTE);

            expect(fileMessages).toHaveLength(3);

            await load(2);

            await vi.waitFor(() => expect(containers.every(getCanvas)).toBe(true), {
                interval: 5,
                timeout: 5000,
            });

            vi.advanceTimersByTime(5 * MINUTE);

            expect(fileMessages).toHaveLength(3);
            expect(vi.getTimerCount()).toBe(0);
        });

        it('draws a kept icon again when the browser refused to draw', async () => {
            const {drawIcon, fileMessages, load} = createFrame();

            view.settings.isDrawingRefused = true;

            const container = drawIcon();

            view.see(container);

            await load(0);

            expect(container).toBeEmptyDOMElement();

            view.settings.isDrawingRefused = false;

            view.leave(container);
            view.see(container);

            await settle();

            expect(getCanvas(container)).not.toBeNull();
            expect(fileMessages).toHaveLength(1);
        });
    });
});
