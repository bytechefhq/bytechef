import type {DomFunctionsType} from '../domFunctions';
import type {LoadPictureType, ReceivePictureType} from './createPicture';

export interface IconI {
    enter: () => void;
    leave: () => void;
    load: LoadPictureType;
}

export function createIcon(dom: DomFunctionsType, loadIcon: LoadPictureType): IconI {
    const receivers = new Set<ReceivePictureType>();

    let bitmap: ImageBitmap | undefined;
    let elementCount = 0;
    let stopLoading: (() => void) | undefined;

    const answer: ReceivePictureType = (loadedBitmap, failure) => {
        bitmap = loadedBitmap;
        stopLoading = undefined;

        for (const receive of receivers) {
            receivers.delete(receive);

            receive(bitmap, failure);
        }

        return bitmap !== undefined;
    };

    return {
        enter: () => {
            elementCount++;
        },
        leave: () => {
            elementCount--;

            if (elementCount === 0) {
                stopLoading?.();

                if (bitmap) {
                    dom.closeBitmap(bitmap);
                }

                bitmap = undefined;
                stopLoading = undefined;
            }
        },
        load: (receive) => {
            receivers.add(receive);

            if (bitmap) {
                queueMicrotask(() => {
                    if (receivers.delete(receive)) {
                        receive(bitmap);
                    }
                });
            } else {
                stopLoading ??= loadIcon(answer);
            }

            return () => {
                receivers.delete(receive);
            };
        },
    };
}
