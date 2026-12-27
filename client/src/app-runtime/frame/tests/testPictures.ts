import {vi} from 'vitest';

import type {PictureDescriptionI, SavedFileDescriptionI} from '../../worker/protocol';

interface SizeI {
    height: number;
    width: number;
}

interface CreatedBitmapI {
    bitmap: TestImageBitmap;
    finish: () => void;
    options: ImageBitmapOptions;
    picture: Blob;
}

class TestImageBitmap {
    isClosed = false;

    constructor(
        readonly width: number,
        readonly height: number
    ) {}

    close() {
        this.isClosed = true;
    }
}

export const PICTURE: PictureDescriptionI = {
    alt: 'A red chair',
    column: 'photo',
    fileId: 7,
    rowId: 5,
    size: 'small',
    tableKey: 'requests',
};

export const SAVED_FILE: SavedFileDescriptionI = {column: 'photo', rowId: 5, tableKey: 'requests'};

export function describePicture(changes: Record<string, unknown> = {}) {
    return JSON.stringify({...PICTURE, ...changes});
}

export function installTestPictures() {
    const bitmaps: CreatedBitmapI[] = [];
    const drawings: {canvas: HTMLCanvasElement; height: number; isClosed: boolean; width: number}[] = [];
    const observers: TestIntersectionObserver[] = [];

    const settings = {
        bitmapSize: undefined as SizeI | undefined,
        hasContext: true,
        isBroken: false,
        isDrawingRefused: false,
        isHeld: false,
    };

    class TestIntersectionObserver {
        readonly targets = new Set<Element>();

        constructor(
            readonly callback: (entries: Partial<IntersectionObserverEntry>[]) => void,
            readonly options: IntersectionObserverInit
        ) {
            observers.push(this);
        }

        observe(target: Element) {
            this.targets.add(target);
        }

        unobserve(target: Element) {
            this.targets.delete(target);
        }
    }

    class TestContext {
        constructor(readonly canvas: HTMLCanvasElement) {}

        drawImage(bitmap: TestImageBitmap, _x: number, _y: number, width: number, height: number) {
            if (settings.isDrawingRefused) {
                throw new Error('The browser refuses to draw.');
            }

            drawings.push({canvas: this.canvas, height, isClosed: bitmap.isClosed, width});
        }
    }

    vi.stubGlobal('CanvasRenderingContext2D', TestContext);
    vi.stubGlobal('ImageBitmap', TestImageBitmap);
    vi.stubGlobal('IntersectionObserver', TestIntersectionObserver);

    vi.stubGlobal('createImageBitmap', async (picture: Blob, options: ImageBitmapOptions) => {
        const {isBroken} = settings;
        const {height, width} = settings.bitmapSize ?? {height: 10, width: 10};

        const bitmap = new TestImageBitmap(width, height);

        await new Promise<void>((resolve) => {
            bitmaps.push({bitmap, finish: resolve, options, picture});

            if (!settings.isHeld) {
                resolve();
            }
        });

        if (isBroken) {
            throw new Error('The picture is broken.');
        }

        return bitmap;
    });

    vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockImplementation(function (this: HTMLCanvasElement) {
        return settings.hasContext ? new TestContext(this) : null;
    } as unknown as HTMLCanvasElement['getContext']);

    const setRatios = (
        elements: Element[],
        intersectionRatio: number,
        isIntersecting = intersectionRatio > 0,
        wantedObservers = observers
    ) => {
        for (const {callback, targets} of wantedObservers) {
            const entries = elements
                .filter((element) => targets.has(element))
                .map((target) => ({intersectionRatio, isIntersecting, target}));

            if (entries.length > 0) {
                callback(entries);
            }
        }
    };

    return {
        bitmaps,
        comeNear: (...elements: Element[]) => setRatios(elements, 1, true, observers.slice(0, 1)),
        drawings,
        isObserved: (element: Element) => observers.some(({targets}) => targets.has(element)),
        leave: (...elements: Element[]) => setRatios(elements, 0),
        observers,
        see: (...elements: Element[]) => setRatios(elements, 1),
        setRatios,
        settings,
    };
}

export const settle = async () => {
    for (let count = 0; count < 20; count++) {
        await Promise.resolve();
    }
};
