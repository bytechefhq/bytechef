// @vitest-environment jsdom
import {act, Fragment, StrictMode} from 'react';
import {renderToString} from 'react-dom/server';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {HTML, pngBytes, SVG} from '../../library/src/test/pictureFiles';
import {Picture as TemplatePicture, type PictureProps} from '../template/src/components/files/picture';
import {FileError, loadPicture} from './fake-files';
import {removeAll, render} from './render';

type LoadOptionsType = Parameters<typeof loadPicture>[0];

interface StartedLoadI extends LoadOptionsType {
    fail: (error: Error) => Promise<void>;
    finish: () => Promise<void>;
}

interface ObserverI {
    callback: IntersectionObserverCallback;
    isConnected: boolean;
    options?: IntersectionObserverInit;
    targets: Set<Element>;
}

const FAILED_MESSAGE = 'The picture could not be loaded';
const MINUTE = 60_000;
const NOT_FOUND_MESSAGE = 'The file does not exist';
const ROW_FILE = {id: 9, isPicture: true, name: 'chair.png', size: 5, type: 'image/png'};
const ROW_FILE_AGAIN = {type: 'image/png', size: 5, name: 'chair.png', isPicture: true, id: 9};
const UPLOAD = {isPicture: true, name: 'chair.png', size: 5, type: 'image/png', uploadId: 'upload-1'};

const notFound = () => new FileError(NOT_FOUND_MESSAGE, {canRetry: false});

const notLoaded = () => new FileError(FAILED_MESSAGE, {canRetry: true});

describe('Picture', () => {
    let Picture = TemplatePicture;
    let addresses: string[] = [];
    let getVisibilityListenerCount = () => 0;
    let loads: StartedLoadI[] = [];
    let observers: ObserverI[] = [];

    beforeEach(() => {
        Picture = TemplatePicture;
        addresses = [];
        loads = [];
        observers = [];

        let addressCount = 0;

        vi.useFakeTimers({toFake: ['clearTimeout', 'performance', 'setTimeout']});

        const visibilityListeners = new Set<unknown>();

        const addEventListener = document.addEventListener.bind(document);
        const removeEventListener = document.removeEventListener.bind(document);

        vi.spyOn(document, 'addEventListener').mockImplementation(
            (...parameters: Parameters<typeof addEventListener>) => {
                if (parameters[0] === 'visibilitychange') {
                    visibilityListeners.add(parameters[1]);
                }

                addEventListener(...parameters);
            }
        );

        vi.spyOn(document, 'removeEventListener').mockImplementation(
            (...parameters: Parameters<typeof removeEventListener>) => {
                if (parameters[0] === 'visibilitychange') {
                    visibilityListeners.delete(parameters[1]);
                }

                removeEventListener(...parameters);
            }
        );

        getVisibilityListenerCount = () => visibilityListeners.size;

        vi.stubGlobal(
            'IntersectionObserver',
            class {
                private readonly observer: ObserverI;

                constructor(callback: IntersectionObserverCallback, options?: IntersectionObserverInit) {
                    this.observer = {callback, isConnected: true, options, targets: new Set()};

                    observers.push(this.observer);
                }

                disconnect() {
                    this.observer.isConnected = false;
                }

                observe(target: Element) {
                    this.observer.targets.add(target);
                }
            }
        );

        Object.assign(URL, {
            createObjectURL: vi.fn(() => {
                const address = `blob:picture-${++addressCount}`;

                addresses.push(address);

                return address;
            }),
            revokeObjectURL: vi.fn((address: string) => {
                expect(addresses).toContain(address);

                addresses = addresses.filter((openAddress) => openAddress !== address);
            }),
        });

        loadPicture.mockReset();

        loadPicture.mockImplementation(
            (options) =>
                new Promise((resolve, reject) => {
                    loads.push({
                        ...options,
                        fail: (error) => act(async () => reject(error)),
                        finish: () => act(async () => resolve(new Blob(['bytes'], {type: 'image/png'}))),
                    });
                })
        );
    });

    afterEach(async () => {
        await removeAll();

        const timerCount = vi.getTimerCount();
        const visibilityListenerCount = getVisibilityListenerCount();

        Reflect.deleteProperty(document, 'hidden');

        vi.restoreAllMocks();
        vi.unstubAllGlobals();
        vi.useRealTimers();

        expect(timerCount).toBe(0);
        expect(visibilityListenerCount).toBe(0);
    });

    const move = (intersectionRatio: number, isIntersecting = intersectionRatio > 0, target?: Element) =>
        act(async () => {
            for (const {callback, isConnected, targets} of observers) {
                if (isConnected && (!target || targets.has(target))) {
                    const entries = [...targets].map((target) => ({intersectionRatio, isIntersecting, target}));

                    callback(entries as unknown as IntersectionObserverEntry[], {} as IntersectionObserver);
                }
            }
        });

    const passTime = (time: number) => act(async () => vi.advanceTimersByTime(time));

    const startPicture = async (initialProps: Partial<PictureProps> = {}) => {
        let props: PictureProps = {
            alt: 'A red chair',
            column: 'photo',
            file: ROW_FILE,
            rowId: 5,
            tableKey: 'requests',
            ...initialProps,
        };

        const {container, show} = await render(<Picture {...props} />);

        return {
            change: (changes: Partial<PictureProps>) => {
                props = {...props, ...changes};

                return show(<Picture {...props} />);
            },
            container,
            getBox: () => container.firstElementChild as HTMLElement,
            getImage: () => container.querySelector('img'),
            show,
        };
    };

    const startRealSdk = async () => {
        vi.resetModules();

        ({Picture} = await import('../template/src/components/files/picture'));

        const fakeFiles = await import('./fake-files');
        const pictures = await import('../../library/src/files/pictures');

        return {loadPicture: fakeFiles.loadPicture, loadRealPicture: pictures.loadPicture};
    };

    const showTab = (isShown: boolean) =>
        act(async () => {
            Object.defineProperty(document, 'hidden', {configurable: true, get: () => !isShown});

            document.dispatchEvent(new Event('visibilitychange'));
        });

    const startPictures = async (count: number, Wrapper: typeof Fragment | typeof StrictMode = Fragment) => {
        const {container} = await render(
            <Wrapper>
                {Array.from({length: count}, (_, index) => (
                    <Picture
                        alt={`Chair ${index}`}
                        column="photo"
                        file={ROW_FILE}
                        key={index}
                        rowId={index}
                        tableKey="requests"
                    />
                ))}
            </Wrapper>
        );

        await move(1);

        return {
            boxes: [...container.children],
            getImageCount: () => container.querySelectorAll('img').length,
        };
    };

    const startLoadedPicture = async (initialProps: Partial<PictureProps> = {}) => {
        const picture = await startPicture(initialProps);

        await move(1);
        await loads[0]!.finish();

        return picture;
    };

    describe('request', () => {
        it('is made near the view only, once', async () => {
            const {container} = await startPicture();

            expect(observers.map(({options}) => options)).toEqual([
                {root: document, rootMargin: '200px', threshold: [0, 0.01]},
            ]);
            expect(loads).toHaveLength(0);

            await move(0, true);

            expect(loads).toHaveLength(0);

            await move(0.01);
            await move(1);

            expect(loads).toEqual([expect.objectContaining({column: 'photo', rowId: 5, tableKey: 'requests'})]);
            expect(container.textContent).toBe('A red chair');
        });

        it.each([
            ['null', null],
            ['an upload without a row', UPLOAD],
            ['a file that is no picture', {...ROW_FILE, isPicture: false}],
        ])('is not made for %s, which shows nothing', async (_, file) => {
            const {change, container} = await startPicture({file});

            await move(1);

            expect(container.childNodes).toHaveLength(0);
            expect(loads).toHaveLength(0);

            await change({file: ROW_FILE});
            await move(1);

            expect(loads).toHaveLength(1);
        });

        it('ends when the picture leaves the view, and is made again when it comes back', async () => {
            const {container, getImage} = await startPicture();

            await move(1);
            await move(0);

            expect(loads[0]!.signal!.aborted).toBe(true);

            await loads[0]!.fail(notLoaded());
            await passTime(5 * MINUTE);

            expect(container.textContent).toBe('A red chair');
            expect(loads).toHaveLength(1);

            await move(1);
            await loads[1]!.finish();

            expect(getImage()).not.toBeNull();
        });

        it('ends when the picture is removed', async () => {
            await startPicture();

            await move(1);
            await removeAll();

            expect(loads[0]!.signal!.aborted).toBe(true);
            expect(observers.some(({isConnected}) => isConnected)).toBe(false);
            expect(URL.createObjectURL).not.toHaveBeenCalled();
        });

        it('leaves no address and no second request when React runs the effects twice', async () => {
            const {show} = await startPicture();

            await show(
                <StrictMode>
                    <Picture alt="Desk" column="photo" file={ROW_FILE} rowId={6} tableKey="requests" />
                </StrictMode>
            );

            await move(1);

            expect(loads).toHaveLength(1);

            await loads[0]!.finish();

            expect(addresses).toHaveLength(1);

            await removeAll();

            expect(addresses).toEqual([]);
        });
    });

    describe('picture', () => {
        it('is an image with its alt, whose address is in no link', async () => {
            const {container, getImage} = await startLoadedPicture();

            expect(getImage()!.getAttribute('src')).toBe('blob:picture-1');
            expect(getImage()!.alt).toBe('A red chair');
            expect(container.textContent).toBe('');
            expect(container.querySelector('a')).toBeNull();
            expect(container.innerHTML.split('blob:')).toHaveLength(2);
        });

        it('stays when it leaves the view, without another request', async () => {
            const {getImage} = await startLoadedPicture();

            await move(0);
            await passTime(5 * MINUTE);
            await move(1);

            expect(getImage()!.getAttribute('src')).toBe('blob:picture-1');
            expect(loads).toHaveLength(1);
        });

        it.each([
            ['row', {rowId: 6}],
            ['file', {file: {...ROW_FILE, id: 10}}],
            ['column', {column: 'scan'}],
            ['table', {tableKey: 'other'}],
        ])('releases its address and loads again for another %s', async (_, changes) => {
            const {change, container, getImage} = await startLoadedPicture();

            await change({...changes, alt: 'A desk'});

            expect(addresses).toEqual([]);
            expect(getImage()).toBeNull();
            expect(container.textContent).toBe('A desk');

            await move(1);

            expect(loads).toHaveLength(2);

            await loads[1]!.finish();

            expect(getImage()!.getAttribute('src')).toBe('blob:picture-2');
            expect(addresses).toEqual(['blob:picture-2']);
        });

        it('ends the request for the old row and never shows its picture', async () => {
            const {change, getImage} = await startPicture();

            await move(1);
            await change({rowId: 6});

            expect(loads[0]!.signal!.aborted).toBe(true);

            await loads[0]!.finish();

            expect(getImage()).toBeNull();
            expect(URL.createObjectURL).not.toHaveBeenCalled();
        });

        it('stays for the same value in a new object, another alt and another size', async () => {
            const {change, getImage} = await startLoadedPicture();

            const image = getImage();

            await change({alt: 'A blue chair', file: ROW_FILE_AGAIN, size: 'large'});

            expect(getImage()).toBe(image);
            expect(image!.alt).toBe('A blue chair');
            expect(loads).toHaveLength(1);
            expect(addresses).toEqual(['blob:picture-1']);
        });

        it('goes with its address when the cell becomes empty', async () => {
            const {change, container} = await startLoadedPicture();

            await change({file: null});

            expect(container.childNodes).toHaveLength(0);
            expect(addresses).toEqual([]);
        });

        it('releases its address when it is removed', async () => {
            await startLoadedPicture();

            expect(addresses).toHaveLength(1);

            await removeAll();

            expect(addresses).toEqual([]);
        });
    });

    describe('size', () => {
        it.each([
            [undefined, ['size-40']],
            ['small', ['size-16']],
            ['medium', ['size-40']],
            ['large', ['aspect-square', 'max-w-160', 'min-w-16', 'w-full']],
        ] as const)('%s has the same box before, with and without a picture', async (size, classNames) => {
            const {getBox, getImage} = await startPicture({size});

            const {className} = getBox();

            expect(className.split(' ')).toEqual(expect.arrayContaining([...classNames, 'relative']));
            expect(getBox().firstElementChild!.className.split(' ')).toEqual(
                expect.arrayContaining(['absolute', 'inset-0', 'size-full'])
            );

            await move(1);
            await loads[0]!.fail(notLoaded());

            expect(getBox().className).toBe(className);

            await passTime(MINUTE);
            await loads[1]!.finish();

            expect(getBox().className).toBe(className);
            expect(getBox().childNodes).toHaveLength(1);
            expect(getImage()!.className.split(' ')).toEqual(
                expect.arrayContaining(['absolute', 'inset-0', 'object-scale-down', 'size-full'])
            );
        });

        it('is there with the alt when the server draws the page', () => {
            const page = renderToString(
                <Picture alt="A red chair" column="photo" file={ROW_FILE} rowId={5} tableKey="requests" />
            );

            expect(page).toContain('size-40');
            expect(page).toContain('A red chair');
            expect(page).not.toContain('<img');
            expect(vi.getTimerCount()).toBe(0);
        });
    });

    describe('failure', () => {
        it('shows the message and the alt', async () => {
            const {change, container, getImage} = await startPicture();

            await move(1);
            await loads[0]!.fail(notFound());

            expect(container.textContent).toBe(`${NOT_FOUND_MESSAGE}\nA red chair`);
            expect(getImage()).toBeNull();

            await change({alt: 'A chair'});

            expect(container.textContent).toBe(`${NOT_FOUND_MESSAGE}\nA chair`);
        });

        it('shows a text for people when the browser makes no address for it', async () => {
            const {getBox} = await startPicture();

            await move(1);

            vi.mocked(URL.createObjectURL).mockImplementationOnce(() => {
                throw new TypeError('Failed to execute createObjectURL');
            });

            await loads[0]!.finish();

            expect(getBox().textContent).toContain(FAILED_MESSAGE);
        });

        it('looks different from loading in a small box, which shows only the alt and has the message in its name', async () => {
            const {container} = await startPicture({size: 'small'});

            const loadingBox = container.querySelector('[role=img]')!;

            expect(loadingBox.textContent).toBe('');
            expect(loadingBox.getAttribute('aria-label')).toBe('A red chair');
            expect(loadingBox.hasAttribute('title')).toBe(false);

            await move(1);

            expect(loadingBox.textContent).toBe('');

            await loads[0]!.fail(notFound());

            const text = container.querySelector('[role=img]')!;

            expect(text.textContent).toBe('A red chair');
            expect(text.getAttribute('aria-label')).toBe(`${NOT_FOUND_MESSAGE}. A red chair`);
            expect(text.getAttribute('title')).toBe(`${NOT_FOUND_MESSAGE}\nA red chair`);
        });

        it('looks different from loading in a small box without an alt', async () => {
            const {container} = await startPicture({alt: '', size: 'small'});

            await move(1);

            expect(container.textContent).toBe('');

            await loads[0]!.fail(notFound());

            const box = container.querySelector('[role=img]')!;

            expect(box.textContent).toBe('!');
            expect(box.getAttribute('aria-label')).toBe(NOT_FOUND_MESSAGE);
        });

        it('that can be repeated is followed by a new try once a minute, near the view', async () => {
            const {container, getImage} = await startPicture();

            await move(1);

            for (let count = 1; count <= 3; count++) {
                await loads[count - 1]!.fail(notLoaded());

                expect(container.textContent).toBe(`${FAILED_MESSAGE}\nA red chair`);

                await passTime(MINUTE - 1);

                expect(loads).toHaveLength(count);

                await passTime(1);

                expect(loads).toHaveLength(count + 1);
                expect(container.textContent).toBe(`${FAILED_MESSAGE}\nA red chair`);
            }

            await loads[3]!.finish();

            expect(getImage()).not.toBeNull();
            expect(vi.getTimerCount()).toBe(0);
        });

        it.each(['out of view', 'removed'])('is followed by nothing when the picture is %s', async (state) => {
            const {container} = await startPicture();

            await move(1);
            await loads[0]!.fail(notLoaded());

            if (state === 'removed') {
                await removeAll();
            } else {
                await move(0);

                expect(container.textContent).toBe('A red chair');
            }

            expect(vi.getTimerCount()).toBe(0);
            expect(loads).toHaveLength(1);
        });

        it('that is final is followed by one more request when the picture comes back into view', async () => {
            const {container, getImage} = await startPicture();

            await move(1);
            await loads[0]!.fail(notFound());
            await passTime(5 * MINUTE);

            expect(loads).toHaveLength(1);

            await move(0);

            expect(loads).toHaveLength(1);

            await move(1);

            expect(loads).toHaveLength(2);
            expect(container.textContent).toBe('A red chair');

            await loads[1]!.finish();

            expect(getImage()).not.toBeNull();
        });

        it('of the browser to open the picture shows the alt and takes the image away', async () => {
            const {container, getImage} = await startLoadedPicture();

            await act(async () => {
                getImage()!.dispatchEvent(new Event('error'));
            });

            expect(getImage()).toBeNull();
            expect(container.textContent).toBe(`${FAILED_MESSAGE}\nA red chair`);

            await passTime(5 * MINUTE);

            expect(loads).toHaveLength(1);

            await move(0);

            expect(addresses).toEqual([]);

            await move(1);

            expect(loads).toHaveLength(2);
        });
    });

    describe('many failures', () => {
        const failAll = async (error = notLoaded) => {
            for (const load of loads) {
                await load.fail(error());
            }
        };

        it.each([
            ['', Fragment],
            ['in strict mode', StrictMode],
        ])('are followed by one request a minute in total, the oldest first %s', async (_, Wrapper) => {
            await startPictures(50, Wrapper);

            expect(loads).toHaveLength(50);

            await failAll();

            expect(vi.getTimerCount()).toBe(1);

            for (let count = 1; count <= 52; count++) {
                await passTime(MINUTE - 1);

                expect(loads).toHaveLength(49 + count);

                await passTime(1);

                expect(loads).toHaveLength(50 + count);
                expect(loads.at(-1)!.rowId).toBe((count - 1) % 50);

                await loads.at(-1)!.fail(notLoaded());

                expect(vi.getTimerCount()).toBe(1);
            }
        });

        it('do not put the next request off when another picture fails', async () => {
            await startPictures(3);

            await loads[0]!.fail(notLoaded());
            await passTime(MINUTE / 2);
            await loads[1]!.fail(notLoaded());
            await passTime(MINUTE / 2);

            expect(loads.slice(3).map(({rowId}) => rowId)).toEqual([0]);
        });

        it('go on while a request is still on its way', async () => {
            await startPictures(3);
            await failAll();
            await passTime(MINUTE);
            await passTime(MINUTE);

            expect(loads.slice(3).map(({rowId}) => rowId)).toEqual([0, 1]);
        });

        it.each([
            ['an outage', notLoaded],
            [
                'a sign-in in another tab',
                () => new FileError('You are not signed in.', {canRetry: true, needsSignIn: true}),
            ],
        ])('all end with the first success after %s', async (_, error) => {
            const {getImageCount} = await startPictures(50);

            await failAll(error);
            await passTime(MINUTE);

            expect(loads).toHaveLength(51);

            await loads[50]!.finish();

            expect(loads).toHaveLength(100);

            for (const load of loads.slice(51)) {
                await load.finish();
            }

            expect(getImageCount()).toBe(50);
            expect(vi.getTimerCount()).toBe(0);
            expect(getVisibilityListenerCount()).toBe(0);
        });

        it('that are younger than a minute are not repeated after a success', async () => {
            await passTime(5 * MINUTE);

            const {boxes} = await startPictures(3);

            await move(0, false, boxes[2]);
            await loads[0]!.fail(notLoaded());
            await passTime(MINUTE - 1);
            await loads[1]!.finish();

            expect(loads).toHaveLength(3);
        });

        it('that are final are not repeated after a success', async () => {
            await startPictures(3);

            await loads[0]!.fail(notFound());
            await loads[1]!.fail(notLoaded());
            await passTime(MINUTE);
            await loads[3]!.finish();

            expect(loads.slice(3).map(({rowId}) => rowId)).toEqual([1]);
        });

        it('do not count a picture that left the view', async () => {
            const {boxes} = await startPictures(3);

            await failAll();
            await move(0, false, boxes[0]);
            await passTime(MINUTE);

            expect(loads.slice(3).map(({rowId}) => rowId)).toEqual([1]);

            await loads[3]!.finish();

            expect(loads.slice(3).map(({rowId}) => rowId)).toEqual([1, 2]);
        });

        it('wait while the tab is hidden and go on when it is shown', async () => {
            await startPictures(3);
            await failAll();
            await passTime(MINUTE / 2);
            await showTab(false);

            expect(vi.getTimerCount()).toBe(0);

            await passTime(10 * MINUTE);

            expect(loads).toHaveLength(3);

            await showTab(true);
            await passTime(0);

            expect(loads).toHaveLength(4);

            await loads[3]!.fail(notLoaded());

            for (let count = 0; count < 10; count++) {
                await showTab(false);
                await showTab(true);
            }

            await passTime(MINUTE - 1);

            expect(loads).toHaveLength(4);

            await passTime(1);

            expect(loads).toHaveLength(5);
        });

        it('in a hidden tab are not repeated after a late success', async () => {
            await startPictures(3);
            await loads[0]!.fail(notLoaded());
            await showTab(false);
            await passTime(2 * MINUTE);
            await loads[1]!.finish();
            await loads[2]!.fail(notLoaded());
            await passTime(2 * MINUTE);

            expect(loads).toHaveLength(3);

            await showTab(true);
            await passTime(0);
            await loads[3]!.finish();

            expect(loads.slice(3).map(({rowId}) => rowId)).toEqual([0, 2]);
        });

        it('leave no timer and no listener when the page is left', async () => {
            await startPictures(50);
            await failAll();

            expect(getVisibilityListenerCount()).toBe(1);

            await removeAll();

            expect(vi.getTimerCount()).toBe(0);
            expect(getVisibilityListenerCount()).toBe(0);
        });

        it.each([
            [
                'the server fails',
                async () => Response.json({code: 'FILE_SERVICE_FAILED', message: 'x'}, {status: 502}),
                350,
            ],
            [
                'nobody is signed in',
                async () => Response.json({code: 'APP_USER_REQUIRED', message: 'x'}, {status: 401}),
                60,
            ],
            ['nothing answers', async () => Promise.reject(new TypeError('Failed to fetch')), 35],
        ])(
            'of fifty pictures send few requests in ten minutes when %s',
            {timeout: 30_000},
            async (_, answer, limit) => {
                const sendRequest = vi.fn(answer);

                vi.stubGlobal('fetch', sendRequest);

                const realSdk = await startRealSdk();

                realSdk.loadPicture.mockImplementation(realSdk.loadRealPicture);

                await startPictures(50);

                for (let second = 0; second < 600; second++) {
                    await act(() => vi.advanceTimersByTimeAsync(1000));
                }

                expect(sendRequest.mock.calls.length).toBeGreaterThan(0);
                expect(sendRequest.mock.calls.length).toBeLessThanOrEqual(limit);
            }
        );
    });

    describe('with the bytes of the route', () => {
        const startWithBytes = async (bytes: Uint8Array<ArrayBuffer>) => {
            const fetchContent = vi.fn(
                async () => new Response(bytes, {headers: {'Content-Type': 'application/octet-stream'}})
            );

            vi.stubGlobal('fetch', fetchContent);

            const results: PromiseSettledResult<Blob>[] = [];

            const realSdk = await startRealSdk();

            realSdk.loadPicture.mockImplementation(async (options) => {
                const [result] = await Promise.allSettled([realSdk.loadRealPicture(options)]);

                results.push(result);

                if (result.status === 'rejected') {
                    throw result.reason;
                }

                return result.value;
            });

            const picture = await startPicture();

            await move(1);

            await act(() => vi.waitFor(() => expect(results).toHaveLength(1), {timeout: 5000}));

            expect(fetchContent).toHaveBeenCalledTimes(1);

            return picture;
        };

        it.each([
            ['a web page', HTML],
            ['an SVG', SVG],
        ])('shows the alt and no image for %s that is stored as a picture', async (_, bytes) => {
            const {container, getImage} = await startWithBytes(bytes);

            expect(container.textContent).toBe(`${FAILED_MESSAGE}\nA red chair`);
            expect(getImage()).toBeNull();
            expect(container.innerHTML).not.toContain('blob:');
            expect(URL.createObjectURL).not.toHaveBeenCalled();
        });

        it('shows a PNG', async () => {
            const {getImage} = await startWithBytes(pngBytes());

            expect(getImage()!.getAttribute('src')).toBe('blob:picture-1');
        });
    });
});
