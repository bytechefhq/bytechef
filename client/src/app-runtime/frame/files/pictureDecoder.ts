import {MAXIMUM_SHOWN_PIXELS, toBitmapOptions} from '../../shared/pictureSize';

import type {DomFunctionsType} from '../domFunctions';
import type {PictureLoadedMessageI} from '../frameProtocol';

export type EncodedPictureType = Pick<PictureLoadedMessageI, 'bytes' | 'height' | 'type' | 'width'>;

type ReceiveBitmapType = (bitmap: ImageBitmap | undefined, isLate: boolean) => boolean | void;

interface JobI {
    maximumSide: number;
    picture: EncodedPictureType;
    receive: ReceiveBitmapType;
}

const DECODING_TIME = 60_000;

export function createPictureDecoder(dom: DomFunctionsType) {
    const jobs = new Set<JobI>();

    let isDecoding = false;

    const decode = async ({maximumSide, picture}: JobI) => {
        try {
            return await dom.createBitmap(
                new Blob([picture.bytes], {type: picture.type}),
                toBitmapOptions(picture, maximumSide, MAXIMUM_SHOWN_PIXELS)
            );
        } catch {
            return undefined;
        }
    };

    const decodeNext = async () => {
        const [job] = jobs;

        if (isDecoding || !job) {
            return;
        }

        isDecoding = true;

        let isOver = false;

        const end = (bitmap?: ImageBitmap, isLate = false) => {
            const isFirst = !isOver;

            let isKept: boolean | void = false;

            isOver = true;

            clearTimeout(timeoutId);

            try {
                if (jobs.delete(job)) {
                    isKept = job.receive(bitmap, isLate);
                }
            } finally {
                if (bitmap && !isKept) {
                    dom.closeBitmap(bitmap);
                }

                if (isFirst) {
                    isDecoding = false;

                    void decodeNext();
                }
            }
        };

        const timeoutId = setTimeout(() => end(undefined, true), DECODING_TIME);

        end(await decode(job));
    };

    return (picture: EncodedPictureType, maximumSide: number, receive: ReceiveBitmapType) => {
        const job = {maximumSide, picture, receive};

        jobs.add(job);

        void decodeNext();

        return () => {
            jobs.delete(job);
        };
    };
}
