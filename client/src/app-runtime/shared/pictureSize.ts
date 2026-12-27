export interface PictureSizeI {
    height: number;
    width: number;
}

export const MAXIMUM_SHOWN_PIXELS = 16_000_000;

export function toBitmapOptions(size: PictureSizeI, maximumSide: number, maximumPixels: number): ImageBitmapOptions {
    if (Math.max(size.height, size.width) <= maximumSide) {
        return {};
    }

    const {width} = toTargetSize(size, maximumSide);

    const maximumTurnedWidth = Math.floor(Math.sqrt((maximumPixels * size.height) / size.width));

    return {resizeQuality: 'high', resizeWidth: Math.max(1, Math.min(width, maximumTurnedWidth))};
}

export function toTargetSize({height, width}: PictureSizeI, maximumSide: number): PictureSizeI {
    const scale = Math.min(1, maximumSide / Math.max(height, width));

    return {height: Math.max(1, Math.round(height * scale)), width: Math.max(1, Math.round(width * scale))};
}
