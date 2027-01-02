import type {DomFunctionsType} from '../domFunctions';

export interface DrawingI {
    byteCount: number;
    canvas: HTMLElement;
    key?: string;
    onDrop?: () => void;
}

export type PictureMemoryType = ReturnType<typeof createPictureMemory>;

const MAXIMUM_BYTES = 64 * 1024 * 1024;
const MINIMUM_DRAWING_BYTES = 16 * 1024;

export function createPictureMemory(dom: DomFunctionsType) {
    const hiddenDrawings = new Set<DrawingI>();
    const shownDrawings = new Set<DrawingI>();

    let hiddenBytes = 0;
    let shownBytes = 0;

    const drop = (drawing: DrawingI) => {
        hiddenDrawings.delete(drawing);

        hiddenBytes -= measure(drawing.byteCount);

        drawing.onDrop?.();

        dom.canvasHeight.write(drawing.canvas, 0);
        dom.canvasWidth.write(drawing.canvas, 0);
    };

    const getRoom = () => MAXIMUM_BYTES - shownBytes;

    const hide = (drawing: DrawingI) => {
        if (shownDrawings.delete(drawing)) {
            shownBytes -= measure(drawing.byteCount);
        } else if (!hiddenDrawings.delete(drawing)) {
            return;
        } else {
            hiddenBytes -= measure(drawing.byteCount);
        }

        hiddenDrawings.add(drawing);

        hiddenBytes += measure(drawing.byteCount);
    };

    return {
        add: (drawing: DrawingI) => {
            shownDrawings.add(drawing);

            shownBytes += measure(drawing.byteCount);
        },
        clear: () => {
            [...shownDrawings].forEach(hide);
            [...hiddenDrawings].forEach(drop);
        },
        getRoom,
        hide,
        makeRoom: (byteCount: number, share = 1) => {
            const neededBytes = measure(byteCount);

            if (neededBytes > getRoom() * share) {
                return false;
            }

            for (const drawing of hiddenDrawings) {
                if (hiddenBytes + neededBytes <= getRoom()) {
                    break;
                }

                drop(drawing);
            }

            return true;
        },
        show: (drawing: DrawingI) => {
            if (hiddenDrawings.delete(drawing)) {
                hiddenBytes -= measure(drawing.byteCount);

                shownDrawings.add(drawing);

                shownBytes += measure(drawing.byteCount);
            }
        },
        take: (key: string, onDrop: () => void) => {
            for (const drawing of hiddenDrawings) {
                if (drawing.key === key && !drawing.onDrop) {
                    drawing.onDrop = onDrop;

                    return drawing;
                }
            }

            return undefined;
        },
    };
}

function measure(byteCount: number) {
    return Math.max(byteCount, MINIMUM_DRAWING_BYTES);
}
