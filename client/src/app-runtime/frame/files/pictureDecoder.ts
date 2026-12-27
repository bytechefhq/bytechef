import type {DomFunctionsType} from '../domFunctions';
import type {PictureLoadedMessageI} from '../frameProtocol';

export type EncodedPictureType = Pick<PictureLoadedMessageI, 'bytes' | 'height' | 'type' | 'width'>;

export type PictureDecoderType = ReturnType<typeof createPictureDecoder>;

interface JobI {
    maximumSide: number;
    picture: EncodedPictureType;
    receive: (bitmap: ImageBitmap | undefined) => void;
}

interface SizeI {
    height: number;
    width: number;
}

const MAXIMUM_DECODED_PIXELS = 16_000_000;

export function createPictureDecoder(dom: DomFunctionsType) {
    const jobs = new Set<JobI>();

    let isDecoding = false;

    const decode = async ({maximumSide, picture}: JobI) => {
        try {
            return await dom.createBitmap(
                new Blob([picture.bytes], {type: picture.type}),
                toBitmapOptions(picture, maximumSide)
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

        const bitmap = await decode(job);

        try {
            if (jobs.delete(job)) {
                job.receive(bitmap);
            }
        } finally {
            if (bitmap) {
                dom.closeBitmap(bitmap);
            }

            isDecoding = false;

            void decodeNext();
        }
    };

    return (picture: EncodedPictureType, maximumSide: number, receive: (bitmap: ImageBitmap | undefined) => void) => {
        const job = {maximumSide, picture, receive};

        jobs.add(job);

        void decodeNext();

        return () => {
            jobs.delete(job);
        };
    };
}

export function toDrawingSize({height, width}: SizeI, maximumSide: number): SizeI {
    const scale = Math.min(1, maximumSide / Math.max(height, width));

    return {height: Math.max(1, Math.round(height * scale)), width: Math.max(1, Math.round(width * scale))};
}

function toBitmapOptions(size: SizeI, maximumSide: number): ImageBitmapOptions {
    if (Math.max(size.height, size.width) <= maximumSide) {
        return {};
    }

    const {width} = toDrawingSize(size, maximumSide);

    const maximumTurnedWidth = Math.floor(Math.sqrt((MAXIMUM_DECODED_PIXELS * size.height) / size.width));

    return {resizeQuality: 'high', resizeWidth: Math.max(1, Math.min(width, maximumTurnedWidth))};
}
