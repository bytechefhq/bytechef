// @vitest-environment jsdom
import {act, StrictMode} from 'react';
import {renderToString} from 'react-dom/server';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {loadPicture as loadRealPicture} from '../../library/src/files/pictures';
import {HTML, pngBytes, SVG} from '../../library/src/test/pictureFiles';
import {Picture, type PictureProps} from '../template/src/components/files/picture';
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
    let addresses: string[] = [];
    let loads: StartedLoadI[] = [];
    let observers: ObserverI[] = [];

    beforeEach(() => {
        addresses = [];
        loads = [];
        observers = [];

        let addressCount = 0;

        vi.useFakeTimers({toFake: ['clearTimeout', 'performance', 'setTimeout']});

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

        vi.unstubAllGlobals();
        vi.useRealTimers();
    });

    const move = (intersectionRatio: number, isIntersecting = intersectionRatio > 0) =>
        act(async () => {
            for (const {callback, isConnected, targets} of observers) {
                if (isConnected) {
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

        it('shows only the alt in a small box and puts the message into its name', async () => {
            const {container} = await startPicture({size: 'small'});

            await move(1);
            await loads[0]!.fail(notFound());

            const text = container.querySelector('[role=img]')!;

            expect(text.textContent).toBe('A red chair');
            expect(text.getAttribute('aria-label')).toBe(`${NOT_FOUND_MESSAGE}. A red chair`);
            expect(text.getAttribute('title')).toBe(`${NOT_FOUND_MESSAGE}\nA red chair`);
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

    describe('with the bytes of the route', () => {
        const startWithBytes = async (bytes: Uint8Array<ArrayBuffer>) => {
            const fetchContent = vi.fn(
                async () => new Response(bytes, {headers: {'Content-Type': 'application/octet-stream'}})
            );

            vi.stubGlobal('fetch', fetchContent);

            const results: PromiseSettledResult<Blob>[] = [];

            loadPicture.mockImplementation(async (options) => {
                const [result] = await Promise.allSettled([loadRealPicture(options)]);

                results.push(result);

                if (result.status === 'rejected') {
                    throw result.reason;
                }

                return result.value;
            });

            const picture = await startPicture();

            await move(1);

            await act(() => vi.waitFor(() => expect(results).toHaveLength(1)));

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
