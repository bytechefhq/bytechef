import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {describePicture, installTestPictures, settle} from './testPictures';
import {createTestRenderer} from './testRenderer';

import type {FileAnswerType} from '../frameProtocol';

const FAILED_MESSAGE = 'The picture could not be loaded';
const INVALID_MESSAGE = 'The description of the picture is not valid.';
const TOO_MANY_MESSAGE = 'The app shows too many pictures at once.';

const MINUTE = 60_000;

describe('the picture', () => {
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
            answer,
            describe: (changes: Record<string, unknown>, nodeId = 1) =>
                frame.draw([['attributes', nodeId, {picture: describePicture(changes)}]]),
            drawPicture: (changes: Record<string, unknown> = {}, nodeId = 1) =>
                frame.drawElement('picture', {picture: describePicture(changes)}, nodeId),
            drawPictures: (count: number, changes: Record<string, unknown> = {}) => {
                frame.draw(
                    Array.from({length: count}, (_, index) => index + 1).flatMap((nodeId) => [
                        ['create', nodeId, 'picture'],
                        ['attributes', nodeId, {picture: describePicture({...changes, rowId: nodeId})}],
                        ['append', 0, nodeId],
                    ])
                );

                return [...frame.root.children] as HTMLElement[];
            },
            fail: (requestId: number, canRetry: boolean, message = 'Refused') =>
                answer(requestId, {canRetry, kind: 'fileFailed', message}),
            getErrorTexts: () => frame.getErrors().map(({message}) => message),
            getRequests: () => frame.fileMessages.map(({kind, requestId}) => [kind, requestId]),
            load: (requestId: number, width = 40, height = 30) => {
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

    const getBox = (container: HTMLElement) => container.querySelector('.picture-box')!;

    describe('description', () => {
        it('draws a canvas with a name after it was seen, in a place that keeps its class', async () => {
            const {drawPicture, fileMessages, load, messages} = createFrame();

            const container = drawPicture();

            expect(container.className).toBe('picture picture-small');
            expect(getBox(container)).toHaveAccessibleName('A red chair');
            expect(getBox(container)).toHaveAttribute('role', 'img');
            expect(getBox(container)).toHaveTextContent('');
            expect(fileMessages).toEqual([]);

            view.see(container);

            expect(fileMessages).toEqual([
                {column: 'photo', kind: 'loadPicture', requestId: 0, rowId: 5, tableKey: 'requests', version: 1},
            ]);

            await load(0);

            const canvas = getCanvas(container)!;

            expect(vi.getTimerCount()).toBe(0);
            expect(container.childNodes).toHaveLength(1);
            expect(canvas).toHaveAttribute('role', 'img');
            expect(canvas).toHaveAccessibleName('A red chair');
            expect([canvas.width, canvas.height]).toEqual([40, 30]);
            expect(container.className).toBe('picture picture-small');
            expect(messages).toEqual([]);
        });

        it.each([
            ['no text', undefined],
            ['text that is no JSON', '{'],
            ['an unknown field', describePicture({purpose: 'SAVE'})],
            ['no alt', describePicture({alt: undefined})],
            ['an alt that is no text', describePicture({alt: 5})],
            ['an unknown size', describePicture({size: 'huge'})],
            ['a size of every object', describePicture({size: 'constructor'})],
            ['an empty column', describePicture({column: ''})],
            ['a table with 1,001 characters', describePicture({tableKey: 'a'.repeat(1001)})],
            ['a row that is no id', describePicture({rowId: 'x'})],
            ['a file that is no id', describePicture({fileId: -1})],
            ['a text above 5,000 characters', describePicture({alt: 'a'.repeat(5000)})],
        ])('reports %s once, shows nothing and asks for nothing', (name, picture) => {
            const {draw, drawElement, fileMessages, getErrorTexts} = createFrame();

            const container = drawElement('picture', {picture});

            draw([['attributes', 1, {picture}]]);

            view.see(container);

            expect(container).toBeEmptyDOMElement();
            expect(fileMessages).toEqual([]);
            expect(getErrorTexts()).toEqual([INVALID_MESSAGE]);
        });

        it('takes a drawn picture away when the next description is wrong', async () => {
            const {describe, drawPicture, load} = createFrame();

            const container = drawPicture();

            view.see(container);

            await load(0);

            describe({size: 'huge'});

            expect(container).toBeEmptyDOMElement();
            expect(view.isObserved(container)).toBe(false);
        });

        it('reports an empty alt once and draws the picture', () => {
            const {describe, drawPicture, fileMessages, getErrorTexts} = createFrame();

            view.see(drawPicture({alt: ' '}));

            describe({alt: ''});

            expect(getErrorTexts()).toEqual(["A picture needs a text in 'alt' that says what it shows."]);
            expect(fileMessages).toHaveLength(1);
        });

        it('shows the alt text without a file and asks for nothing', () => {
            const {drawPicture, fileMessages} = createFrame();

            const container = drawPicture({fileId: null});

            view.see(container);

            expect(getBox(container)).toHaveTextContent('A red chair');
            expect(getBox(container)).not.toHaveAttribute('role');
            expect(fileMessages).toEqual([]);
        });

        it('takes no other attribute, no child and no place in a text', () => {
            const {draw, drawElement, getErrorTexts, root} = createFrame();

            const container = drawElement('picture', {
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
            expect(container.getAttributeNames()).toEqual(['class']);
            expect(getErrorTexts()).toEqual([
                "The attribute 'src' is not available in a picture.",
                "The attribute 'style' is not available in a picture.",
                'A picture cannot have children.',
                "A picture cannot be inside the element 'select'.",
                "A picture cannot be inside the element 'option'.",
                "A picture cannot be inside the element 'textarea'.",
            ]);
        });

        it('counts its description as text of the app', () => {
            const {drawPicture, getBudgets} = createFrame();

            for (let nodeId = 1; nodeId <= 100; nodeId++) {
                drawPicture({alt: `${nodeId} `.padEnd(4900, 'a')}, nodeId);
            }

            expect(getBudgets()).toEqual([]);

            drawPicture({alt: 'a'.repeat(4900)}, 200);

            expect(getBudgets()).toEqual(['text']);
        });

        it('loads 500 pictures, shows the alt text of the next one and loads it when a place is free', () => {
            const {draw, drawPicture, drawPictures, fileMessages, getBudgets, getErrorTexts, root} = createFrame();

            drawPictures(500);

            const lateContainer = drawPicture({alt: 'Late', rowId: 501}, 501);

            drawPicture({fileId: null, rowId: 502}, 502);

            const containers = [...root.children] as HTMLElement[];

            view.see(...containers);

            expect(fileMessages).toHaveLength(500);
            expect(getBox(lateContainer)).toHaveTextContent('Late');
            expect(getBudgets()).toEqual([]);
            expect(getErrorTexts()).toEqual([TOO_MANY_MESSAGE]);

            draw([['remove', 7]]);

            view.see(lateContainer);

            expect(fileMessages.slice(500).map(({kind}) => kind)).toEqual(['cancelFile', 'loadPicture']);
            expect(getErrorTexts()).toHaveLength(1);
        });
    });

    it('gives its place to a waiting picture when its file is gone', () => {
        const {describe, drawPicture, drawPictures, fileMessages, root} = createFrame();

        drawPictures(500);

        const lateContainer = drawPicture({rowId: 501}, 501);

        view.see(...root.children);

        expect(fileMessages).toHaveLength(500);

        describe({fileId: null, rowId: 7}, 7);

        view.see(lateContainer);

        expect(fileMessages.at(-1)).toMatchObject({kind: 'loadPicture', rowId: 501});
    });

    describe('view', () => {
        it('watches the document with a margin of 200 pixels and without', () => {
            createFrame();

            expect(view.observers.map(({options}) => options)).toEqual([
                {root: document, rootMargin: '200px', threshold: [0, 0.01]},
                {root: document, rootMargin: '0px', threshold: [0, 0.01]},
            ]);
        });

        it('asks for nothing while a picture only touches the view', () => {
            const {drawPicture, fileMessages} = createFrame();

            view.setRatios([drawPicture()], 0, true);

            expect(fileMessages).toEqual([]);
        });

        it('cancels a picture that leaves the view and asks for it again when it comes back', async () => {
            const {drawPicture, getRequests, load} = createFrame();

            const container = drawPicture();

            view.see(container);
            view.leave(container);

            await load(0);

            expect(getCanvas(container)).toBeNull();

            view.see(container);

            await load(1);

            expect(getRequests()).toEqual([
                ['loadPicture', 0],
                ['cancelFile', 0],
                ['loadPicture', 1],
            ]);
            expect(getCanvas(container)).not.toBeNull();
        });

        it('cancels those that leave before it asks for those that enter', () => {
            const {drawPicture, getRequests} = createFrame();

            const first = drawPicture({rowId: 1}, 1);
            const second = drawPicture({rowId: 2}, 2);

            view.see(second);

            const [{callback}] = view.observers;

            callback([
                {intersectionRatio: 1, isIntersecting: true, target: first},
                {intersectionRatio: 0, isIntersecting: false, target: second},
            ]);

            expect(getRequests()).toEqual([
                ['loadPicture', 0],
                ['cancelFile', 0],
                ['loadPicture', 1],
            ]);
        });

        it('loads after an answer of the observer that came while nothing was watched', () => {
            const {describe, drawPicture, fileMessages} = createFrame();

            const container = drawPicture({fileId: null});

            for (const {callback} of view.observers) {
                callback([{intersectionRatio: 1, isIntersecting: true, target: container}]);
            }

            describe({fileId: 7});

            view.see(container);

            expect(fileMessages).toHaveLength(1);
        });

        it('keeps the drawing of a picture that left the view', async () => {
            const {drawPicture, fileMessages, load} = createFrame();

            const container = drawPicture();

            view.see(container);

            await load(0);

            const canvas = getCanvas(container);

            view.leave(container);
            view.see(container);

            expect(getCanvas(container)).toBe(canvas);
            expect(fileMessages).toHaveLength(1);
        });
    });

    describe('changes', () => {
        it('asks for nothing when the app draws the same picture again and again', () => {
            const {describe, drawPicture, fileMessages} = createFrame();

            view.see(drawPicture());

            for (let count = 0; count < 100; count++) {
                describe(count % 2 ? {} : {alt: `Chair ${count}`});
            }

            expect(fileMessages).toHaveLength(1);
        });

        it('takes another alt without loading, while it loads and afterwards', async () => {
            const {describe, drawPicture, fileMessages, load} = createFrame();

            const container = drawPicture();

            view.see(container);

            describe({alt: 'A blue chair'});

            expect(getBox(container)).toHaveAccessibleName('A blue chair');

            await load(0);

            expect(getCanvas(container)).toHaveAccessibleName('A blue chair');

            describe({alt: 'A green chair'});

            expect(getCanvas(container)).toHaveAccessibleName('A green chair');
            expect(fileMessages).toHaveLength(1);
        });

        it.each([{fileId: 8}, {rowId: 6}, {column: 'scan'}, {tableKey: 'other'}, {size: 'large'}])(
            'loads again for another %j and ignores the late answer',
            async (changes) => {
                const {describe, drawPicture, getRequests, load} = createFrame();

                const container = drawPicture();

                view.see(container);

                describe(changes);

                view.see(container);

                await load(0);

                expect(getCanvas(container)).toBeNull();

                await load(1);

                expect(getCanvas(container)).not.toBeNull();
                expect(getRequests()).toEqual([
                    ['loadPicture', 0],
                    ['cancelFile', 0],
                    ['loadPicture', 1],
                ]);
            }
        );

        it('does not leave the old picture in place of a new one', async () => {
            const {describe, drawPicture, load} = createFrame();

            const container = drawPicture();

            view.see(container);

            await load(0);

            describe({alt: 'New', fileId: 8});

            expect(getCanvas(container)).toBeNull();
            expect(getBox(container)).toHaveAccessibleName('New');
        });

        it('finds the drawing of a removed picture again, by all parts of its place', async () => {
            const {draw, drawPicture, fileMessages, load} = createFrame();

            const container = drawPicture();

            view.see(container);

            await load(0);

            const canvas = getCanvas(container);

            draw([['remove', 1]]);

            expect(view.isObserved(container)).toBe(false);
            expect(container).toBeEmptyDOMElement();

            for (const [index, changes] of [
                {fileId: 8},
                {rowId: 6},
                {column: 'scan'},
                {tableKey: 'other'},
                {size: 'large'},
            ].entries()) {
                expect(getCanvas(drawPicture(changes, index + 2))).toBeNull();
            }

            const nextContainer = drawPicture({alt: 'Again'}, 10);

            expect(getCanvas(nextContainer)).toBe(canvas);
            expect(canvas).toHaveAccessibleName('Again');
            expect(getCanvas(drawPicture({}, 11))).toBeNull();

            view.see(nextContainer);

            expect(fileMessages).toHaveLength(1);
        });

        it('cancels the request of a removed picture', () => {
            const {draw, drawPicture, getRequests} = createFrame();

            view.see(drawPicture());

            draw([['remove', 1]]);

            expect(getRequests()).toEqual([
                ['loadPicture', 0],
                ['cancelFile', 0],
            ]);
        });

        it('keeps a drawing when the picture is moved', async () => {
            const {draw, drawPicture, fileMessages, load, root} = createFrame();

            const container = drawPicture();

            view.see(container);

            await load(0);

            draw([
                ['create', 2, 'section'],
                ['append', 0, 2],
                ['append', 2, 1],
            ]);

            expect(getCanvas(root.querySelector('section')!)).not.toBeNull();
            expect(fileMessages).toHaveLength(1);
        });
    });

    describe('drawing', () => {
        it.each([
            ['small', 2000, 1000, 128, 64],
            ['medium', 1000, 2000, 160, 320],
            ['large', 4000, 3000, 1280, 960],
            ['large', 300, 200, 300, 200],
            ['small', 5, 5000, 1, 128],
        ])(
            'draws a %s picture of %i x %i with %i x %i pixels',
            async (size, width, height, drawnWidth, drawnHeight) => {
                const {drawPicture, load} = createFrame();

                view.see(drawPicture({size}));

                await load(0, width, height);

                expect(view.drawings).toMatchObject([{height: drawnHeight, isClosed: false, width: drawnWidth}]);
                expect(view.bitmaps[0].options).toEqual(
                    drawnWidth === width ? {} : {resizeQuality: 'high', resizeWidth: drawnWidth}
                );
                expect(view.bitmaps[0].bitmap.isClosed).toBe(true);
            }
        );

        it('takes the proportions from the bitmap and never decodes a turned one above 16 million pixels', async () => {
            const {answer, drawPicture} = createFrame();

            view.settings.bitmapSize = {height: 16_000, width: 1000};

            view.see(drawPicture({size: 'large'}));

            await answer(0, {
                bytes: new ArrayBuffer(3),
                height: 1000,
                kind: 'pictureLoaded',
                type: 'image/png',
                width: 16_000,
            });

            expect(view.bitmaps[0].options.resizeWidth).toBe(1000);
            expect(view.drawings).toMatchObject([{height: 1280, width: 80}]);
        });

        it('decodes one picture at a time and closes each bitmap', async () => {
            const {drawPicture, load} = createFrame();

            view.settings.isHeld = true;

            const containers = [1, 2, 3].map((nodeId) => drawPicture({rowId: nodeId}, nodeId));

            view.see(...containers);

            for (const requestId of [0, 1, 2]) {
                await load(requestId);
            }

            for (const count of [1, 2, 3]) {
                expect(view.bitmaps).toHaveLength(count);
                expect(view.bitmaps[count - 1].bitmap.isClosed).toBe(false);

                view.bitmaps[count - 1].finish();

                await settle();

                expect(view.bitmaps[count - 1].bitmap.isClosed).toBe(true);
            }

            expect(containers.every(getCanvas)).toBe(true);
        });

        it('ends decoding after a minute, goes on with the next picture and closes a late bitmap', async () => {
            const {drawPicture, fileMessages, load} = createFrame();

            view.settings.isHeld = true;

            const containers = [1, 2].map((nodeId) => drawPicture({rowId: nodeId}, nodeId));

            view.see(...containers);

            await load(0);
            await load(1);

            vi.advanceTimersByTime(MINUTE - 1);

            await settle();

            expect(view.bitmaps).toHaveLength(1);

            vi.advanceTimersByTime(1);

            await settle();

            expect(getBox(containers[0])).toHaveAccessibleName(`${FAILED_MESSAGE}. A red chair`);
            expect(view.bitmaps).toHaveLength(2);

            view.bitmaps[0].finish();
            view.bitmaps[1].finish();

            await settle();

            expect(view.bitmaps.map(({bitmap}) => bitmap.isClosed)).toEqual([true, true]);
            expect(containers.map((container) => getCanvas(container) !== null)).toEqual([false, true]);
            expect(view.drawings).toHaveLength(1);
            expect(fileMessages.at(-1)).toMatchObject({kind: 'loadPicture', rowId: 1});
        });

        it('shows a failure when the browser refuses to draw, and can ask again', async () => {
            const {drawPicture, fileMessages, load} = createFrame();

            view.settings.isDrawingRefused = true;

            const container = drawPicture();

            view.see(container);

            await load(0);

            expect(getBox(container)).toHaveAccessibleName(`${FAILED_MESSAGE}. A red chair`);
            expect(view.bitmaps[0].bitmap.isClosed).toBe(true);

            view.settings.isDrawingRefused = false;

            view.leave(container);
            view.see(container);

            await load(1);

            expect(getCanvas(container)).not.toBeNull();
            expect(fileMessages).toHaveLength(2);
        });

        it.each(['removed', 'out of view', 'changed', 'ended'])(
            'closes the bitmap of a picture that is %s meanwhile and draws nothing',
            async (state) => {
                const {describe, draw, drawPicture, load, renderer} = createFrame();

                view.settings.isHeld = true;

                const containers = [1, 2].map((nodeId) => drawPicture({rowId: nodeId}, nodeId));

                view.see(...containers);

                await load(0);
                await load(1);

                if (state === 'removed') {
                    draw([
                        ['remove', 1],
                        ['remove', 2],
                    ]);
                } else if (state === 'out of view') {
                    view.leave(...containers);
                } else if (state === 'changed') {
                    describe({fileId: 8}, 1);
                    describe({fileId: 8}, 2);
                } else {
                    renderer.end();
                }

                view.bitmaps[0].finish();

                await settle();

                expect(view.bitmaps).toHaveLength(1);
                expect(view.bitmaps[0].bitmap.isClosed).toBe(true);
                expect(view.drawings).toEqual([]);
            }
        );
    });

    describe('failures', () => {
        it('shows the message and the alt text, which takes a new alt', async () => {
            const {describe, drawPicture, fail} = createFrame();

            const container = drawPicture({size: 'medium'});

            view.see(container);

            await fail(0, false, 'The row does not exist');

            expect(getBox(container)).toHaveTextContent('The row does not exist A red chair');
            expect(getBox(container)).toHaveAttribute('title', 'The row does not exist\nA red chair');
            expect(getBox(container)).not.toHaveAttribute('role');

            describe({alt: 'Chair', size: 'medium'});

            expect(getBox(container)).toHaveTextContent('The row does not exist Chair');
        });

        it('shows only the alt text in a small box and puts the message into its name', async () => {
            const {describe, drawPicture, fail} = createFrame();

            const container = drawPicture();

            view.see(container);

            await fail(0, false, 'The row does not exist');

            expect(getBox(container).textContent).toBe('A red chair');
            expect(getBox(container)).toHaveAttribute('role', 'img');
            expect(getBox(container)).toHaveAccessibleName('The row does not exist. A red chair');
            expect(getBox(container)).toHaveAttribute('title', 'The row does not exist\nA red chair');

            describe({alt: ''});

            expect(getBox(container)).toHaveAccessibleName('The row does not exist');
        });

        it('asks once more after a final answer when the picture comes back into view', async () => {
            const {drawPicture, fail, fileMessages, load} = createFrame();

            const container = drawPicture();

            for (let requestId = 0; requestId < 3; requestId++) {
                view.see(container);
                view.see(container);

                await fail(requestId, false);

                vi.advanceTimersByTime(5 * MINUTE);

                expect(fileMessages).toHaveLength(requestId + 1);
                expect(getBox(container)).toHaveAccessibleName('Refused. A red chair');

                view.leave(container);

                expect(fileMessages).toHaveLength(requestId + 1);
            }

            view.see(container);

            await load(3);

            expect(getCanvas(container)).toHaveAccessibleName('A red chair');
        });

        it('never asks again after a final answer while the picture stays in view', async () => {
            const {draw, drawPicture, fail, fileMessages, load} = createFrame();

            const container = drawPicture();
            const otherContainer = drawPicture({rowId: 6}, 2);

            view.see(container, otherContainer);

            await fail(0, false);

            vi.advanceTimersByTime(5 * MINUTE);

            await load(1);

            expect(fileMessages).toHaveLength(2);
            expect(getBox(container)).toHaveAccessibleName('Refused. A red chair');

            draw([['remove', 1]]);

            expect(fileMessages).toHaveLength(2);
        });

        it('does not ask on each render when the app makes a refused picture anew each time', async () => {
            const {draw, drawPicture, fail, fileMessages} = createFrame();

            view.see(drawPicture());

            await fail(0, false);

            for (let nodeId = 2; nodeId < 50; nodeId++) {
                draw([['remove', nodeId - 1]]);

                const container = drawPicture({}, nodeId);

                view.see(container);

                expect(getBox(container)).toHaveAccessibleName('Refused. A red chair');
            }

            expect(fileMessages).toHaveLength(1);

            vi.advanceTimersByTime(MINUTE);

            view.see(drawPicture({}, 50));

            expect(fileMessages).toHaveLength(2);
        });

        it('ends a picture that cannot be opened', async () => {
            const {drawPicture, fileMessages, load} = createFrame();

            view.settings.isBroken = true;

            const container = drawPicture();

            view.see(container);

            await load(0);

            vi.advanceTimersByTime(5 * MINUTE);

            expect(getBox(container)).toHaveAccessibleName(`${FAILED_MESSAGE}. A red chair`);
            expect(fileMessages).toHaveLength(1);
        });

        it('asks again when a picture comes back into view', async () => {
            const {drawPicture, fail, fileMessages, load} = createFrame();

            const container = drawPicture();

            view.see(container);

            await fail(0, true, FAILED_MESSAGE);

            expect(fileMessages).toHaveLength(1);
            expect(getBox(container)).toHaveAccessibleName(`${FAILED_MESSAGE}. A red chair`);

            view.leave(container);
            view.see(container);

            expect(getBox(container)).toHaveTextContent('');

            await load(1);

            expect(getCanvas(container)).not.toBeNull();
        });

        it('asks again in view when another picture succeeds, at most once a minute', async () => {
            const {drawPicture, fail, fileMessages, load} = createFrame();

            const containers = [1, 2, 3, 4].map((nodeId) => drawPicture({rowId: nodeId}, nodeId));

            view.see(...containers);

            await fail(0, true);

            vi.advanceTimersByTime(MINUTE - 1);

            await load(1);

            expect(fileMessages).toHaveLength(4);

            vi.spyOn(performance, 'now').mockReturnValue(performance.now() + 1);

            await load(2);

            expect(fileMessages).toHaveLength(5);
            expect(fileMessages[4]).toMatchObject({kind: 'loadPicture', rowId: 1});
            expect(getBox(containers[0])).toHaveAccessibleName('Refused. A red chair');

            await fail(4, true);
            await load(3);

            expect(fileMessages).toHaveLength(5);
        });

        it('asks for one of 500 failed pictures a minute, each in its turn', async () => {
            const {drawPictures, fail, fileMessages} = createFrame();

            view.see(...drawPictures(500));

            for (let requestId = 0; requestId < 500; requestId++) {
                await fail(requestId, true);
            }

            expect(vi.getTimerCount()).toBe(1);

            for (let count = 1; count <= 10; count++) {
                vi.advanceTimersByTime(MINUTE - 1);

                expect(fileMessages).toHaveLength(499 + count);

                vi.advanceTimersByTime(1);

                expect(fileMessages).toHaveLength(500 + count);
                expect(fileMessages.at(-1)).toMatchObject({kind: 'loadPicture', rowId: count});

                await fail(499 + count, true);

                expect(vi.getTimerCount()).toBe(1);
            }
        });

        it('asks for a failed picture although an older failure is final', async () => {
            const {drawPictures, fail, fileMessages} = createFrame();

            const [firstContainer, secondContainer] = drawPictures(2);

            view.see(firstContainer);

            await fail(0, false);

            vi.advanceTimersByTime(1);

            view.see(secondContainer);

            await fail(1, true);

            vi.advanceTimersByTime(MINUTE);

            expect(fileMessages).toHaveLength(3);
            expect(fileMessages[2]).toMatchObject({kind: 'loadPicture', rowId: 2});
        });

        it('wakes all failed pictures after an outage without scrolling', async () => {
            const {drawPictures, fail, fileMessages, load} = createFrame();

            const containers = drawPictures(5);

            view.see(...containers);

            for (let requestId = 0; requestId < 5; requestId++) {
                await fail(requestId, true);
            }

            vi.advanceTimersByTime(MINUTE);

            expect(fileMessages).toHaveLength(6);

            await load(5);

            expect(fileMessages).toHaveLength(10);

            for (let requestId = 6; requestId < 10; requestId++) {
                await load(requestId);
            }

            expect(containers.every(getCanvas)).toBe(true);

            vi.advanceTimersByTime(5 * MINUTE);

            expect(fileMessages).toHaveLength(10);
            expect(vi.getTimerCount()).toBe(0);
        });

        it.each(['out of view', 'final', 'ended'])('asks for nothing by time when the failure is %s', async (state) => {
            const {drawPicture, fail, fileMessages, renderer} = createFrame();

            const container = drawPicture();

            view.see(container);

            await fail(0, state !== 'final');

            if (state === 'out of view') {
                view.leave(container);
            } else if (state === 'ended') {
                renderer.end();

                expect(vi.getTimerCount()).toBe(0);
            }

            vi.advanceTimersByTime(5 * MINUTE);

            expect(fileMessages).toHaveLength(1);
            expect(vi.getTimerCount()).toBe(0);
        });

        it('forgets a failure after a success', async () => {
            const {drawPictures, fail, load} = createFrame();

            const containers = drawPictures(12, {size: 'large'});

            view.see(containers[0]);

            await fail(0, true);

            vi.advanceTimersByTime(MINUTE);

            await load(1, 2000, 2000);

            view.leave(containers[0]);

            for (const [index, container] of containers.slice(1).entries()) {
                view.see(container);

                await load(index + 2, 2000, 2000);

                view.leave(container);
            }

            expect(getCanvas(containers[0])).toBeNull();
            expect(getBox(containers[0])).toHaveTextContent('');
            expect(getBox(containers[0])).toHaveAccessibleName('A red chair');
        });

        it('remembers the last 500 final answers', async () => {
            const {draw, drawPicture, drawPictures, fail, fileMessages} = createFrame();

            view.see(...drawPictures(500));

            for (let requestId = 0; requestId < 500; requestId++) {
                await fail(requestId, false);
            }

            draw([['remove', 500]]);

            view.see(drawPicture({rowId: 501}, 501));

            await fail(500, false);

            draw([
                ['remove', 1],
                ['remove', 2],
            ]);

            view.see(drawPicture({rowId: 2}, 602));

            expect(fileMessages).toHaveLength(501);

            view.see(drawPicture({rowId: 1}, 601));

            expect(fileMessages).toHaveLength(502);
        });

        it('says so when the browser gives no canvas', async () => {
            const {drawPicture, load} = createFrame();

            view.settings.hasContext = false;

            const container = drawPicture();

            view.see(container);

            await load(0);

            expect(getBox(container)).toHaveAccessibleName(`${FAILED_MESSAGE}. A red chair`);
            expect(view.bitmaps[0].bitmap.isClosed).toBe(true);
        });
    });

    describe('memory', () => {
        const FULL_SIDE = 1280;
        const FULL_COUNT = 10;

        const measureCanvases = (canvases: Iterable<HTMLCanvasElement>) =>
            [...canvases].reduce((sum, {height, width}) => sum + height * width * 4, 0);

        it('keeps the drawings of 500 large pictures below 64 MB and loads dropped ones again', async () => {
            const {drawPictures, fileMessages, load} = createFrame();

            const containers = drawPictures(500, {size: 'large'});

            let highest = 0;

            for (const [index, container] of containers.entries()) {
                view.see(container);

                await load(index, 2000, 2000);

                highest = Math.max(highest, measureCanvases(new Set(view.drawings.map(({canvas}) => canvas))));

                view.leave(container);
            }

            expect(highest).toBeLessThanOrEqual(64 * 1024 * 1024);
            expect(highest).toBe(FULL_COUNT * FULL_SIDE * FULL_SIDE * 4);
            expect(containers.filter(getCanvas)).toEqual(containers.slice(-FULL_COUNT));

            view.see(containers[0]);

            expect(fileMessages).toHaveLength(501);

            await load(500, 2000, 2000);

            expect(getCanvas(containers[0])).not.toBeNull();
            expect(getCanvas(containers[490])).toBeNull();
        });

        const loadAll = async (load: ReturnType<typeof createFrame>['load'], count: number) => {
            for (let requestId = 0; requestId < count; requestId++) {
                await load(requestId, 2000, 2000);
            }
        };

        it('draws smaller when many large pictures are in view, so that 31 squares fit', async () => {
            const {drawPictures, load} = createFrame();

            const containers = drawPictures(33, {size: 'large'});

            view.see(...containers);

            await loadAll(load, 33);

            expect(view.drawings.map(({width}) => width)).toEqual([
                ...Array.from({length: 7}, () => 1280),
                ...Array.from({length: 9}, () => 640),
                ...Array.from({length: 15}, () => 320),
            ]);
            expect(measureCanvases(view.drawings.map(({canvas}) => canvas))).toBeLessThanOrEqual(64 * 1024 * 1024);
            expect(getCanvas(containers[30])).not.toBeNull();
            expect(getBox(containers[31]).textContent).toBe('A red chair');
        });

        it('lets a picture wait that finds no room, and asks for as many as fit when room comes back', async () => {
            const {draw, drawPictures, fileMessages, load} = createFrame();

            const containers = drawPictures(35, {size: 'large'});

            view.see(...containers);

            await loadAll(load, 35);

            expect(fileMessages).toHaveLength(35);

            view.leave(containers[30]);

            await settle();

            expect(fileMessages).toHaveLength(36);
            expect(fileMessages[35]).toMatchObject({kind: 'loadPicture', rowId: 32});

            await load(35, 2000, 2000);

            draw([['remove', 1]]);

            await settle();

            expect(fileMessages).toHaveLength(39);

            for (const requestId of [36, 37, 38]) {
                await load(requestId, 2000, 2000);
            }

            expect(containers.slice(31).every(getCanvas)).toBe(true);
        });

        it('gives free room to the next picture when a waiting one left', async () => {
            const {drawPictures, fileMessages, load} = createFrame();

            const containers = drawPictures(33, {size: 'large'});

            view.see(...containers);

            await loadAll(load, 33);

            view.leave(containers[31]);
            view.leave(containers[30]);

            await settle();

            expect(fileMessages).toHaveLength(34);
            expect(fileMessages[33]).toMatchObject({kind: 'loadPicture', rowId: 33});
        });

        it('takes the room of pictures that are only near for one that comes into view', async () => {
            const {drawPictures, fileMessages, load} = createFrame();

            const containers = drawPictures(32, {size: 'large'});

            view.see(...containers.slice(0, 5));
            view.comeNear(...containers.slice(5));

            await loadAll(load, 32);

            expect(getCanvas(containers[31])).toBeNull();
            expect(fileMessages).toHaveLength(32);

            view.see(containers[31]);

            expect(fileMessages).toHaveLength(33);

            await load(32, 2000, 2000);

            expect(getCanvas(containers[31])).not.toBeNull();
            expect(containers.slice(0, 5).every(getCanvas)).toBe(true);
            expect(getCanvas(containers[5])).toBeNull();
            expect(getBox(containers[5]).textContent).toBe('A red chair');

            await settle();

            view.see(containers[5]);

            expect(fileMessages.at(-1)).toMatchObject({kind: 'loadPicture', rowId: 6});
        });

        it.each(['see', 'comeNear'] as const)('never drops a picture that came back by %s', async (comeBack) => {
            const {drawPictures, fileMessages, load} = createFrame();

            const [firstContainer, ...containers] = drawPictures(13, {size: 'large'});

            view.see(firstContainer);

            await load(0, 2000, 2000);

            view.leave(firstContainer);
            view[comeBack](firstContainer);

            for (const [index, container] of containers.entries()) {
                view.see(container);

                await load(index + 1, 2000, 2000);

                view.leave(container);
            }

            expect(getCanvas(firstContainer)).not.toBeNull();
            expect(getCanvas(containers[0])).toBeNull();
            expect(fileMessages).toHaveLength(13);
        });

        it('loads a picture again that was drawn smaller, when it is shown anew', async () => {
            const {draw, drawPicture, drawPictures, fileMessages, load} = createFrame();

            view.see(...drawPictures(8, {size: 'large'}));

            await loadAll(load, 8);

            expect(view.drawings.map(({width}) => width)).toEqual([...Array(7).fill(1280), 640]);

            draw(Array.from({length: 8}, (_, index) => ['remove', index + 1]));

            const container = drawPicture({rowId: 8, size: 'large'}, 20);

            view.see(container);

            expect(getCanvas(container)).toBeNull();
            expect(fileMessages).toHaveLength(9);

            await load(8, 2000, 2000);

            expect(getCanvas(container)!.width).toBe(1280);

            const fullContainer = drawPicture({rowId: 7, size: 'large'}, 21);

            expect(getCanvas(fullContainer)!.width).toBe(1280);
        });

        it('takes a small photo again that has its full size without much room', async () => {
            const {draw, drawPicture, drawPictures, load} = createFrame();

            view.see(...drawPictures(31, {size: 'large'}));

            await loadAll(load, 30);

            await load(30, 300, 300);

            draw([['remove', 31]]);

            expect(getCanvas(drawPicture({rowId: 31, size: 'large'}, 40))!.width).toBe(300);
        });

        it('drops the picture that is out of view for the longest time first, also when others give their room', async () => {
            const {drawPicture, drawPictures, load} = createFrame();

            const containers = drawPictures(32, {size: 'large'});
            const oldestContainer = drawPicture({rowId: 40}, 40);

            view.see(oldestContainer);

            await load(0, 2000, 2000);

            view.leave(oldestContainer);
            view.comeNear(...containers.slice(0, 31));

            for (let requestId = 1; requestId <= 31; requestId++) {
                await load(requestId, 2000, 2000);
            }

            expect(getCanvas(oldestContainer)).not.toBeNull();

            view.see(containers[31]);

            await load(32, 2000, 2000);

            expect(getCanvas(containers[31])).not.toBeNull();
            expect(getCanvas(oldestContainer)).toBeNull();
            expect(getCanvas(containers[1])).not.toBeNull();
        });

        it('does not load a picture each minute that failed once and then found no room', async () => {
            const {drawPictures, fail, fileMessages, load} = createFrame();

            const containers = drawPictures(32, {size: 'large'});

            view.see(...containers);

            await loadAll(load, 31);

            await fail(31, true);

            vi.advanceTimersByTime(MINUTE);

            expect(fileMessages).toHaveLength(33);

            await load(32, 2000, 2000);

            expect(getBox(containers[31]).textContent).toBe('A red chair');

            vi.advanceTimersByTime(5 * MINUTE);

            expect(fileMessages).toHaveLength(33);
            expect(vi.getTimerCount()).toBe(0);
        });

        it('lets everything go at the end of the app', async () => {
            const {draw, drawPicture, getRequests, load, renderer} = createFrame();

            const containers = [1, 2, 3].map((nodeId) => drawPicture({rowId: nodeId}, nodeId));

            view.see(...containers);

            await load(0);
            await load(1);

            draw([['remove', 2]]);

            renderer.end();

            expect(view.drawings.map(({canvas}) => [canvas.width, canvas.height])).toEqual([
                [0, 0],
                [0, 0],
            ]);
            expect(containers.some(view.isObserved)).toBe(false);
            expect(getRequests().at(-1)).toEqual(['cancelFile', 2]);
        });
    });
});
