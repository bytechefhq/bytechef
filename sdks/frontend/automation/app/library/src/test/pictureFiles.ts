export const HTML = new TextEncoder().encode('<!doctype html><script>document.title = "ran"</script>');

export const PDF = new TextEncoder().encode('%PDF-1.7 content');

export const SVG = new TextEncoder().encode('<svg xmlns="http://www.w3.org/2000/svg" onload="alert(1)"/>');

export function pngBytes(width = 40, height = 30, size = 45): Uint8Array<ArrayBuffer> {
    const bytes = new Uint8Array(size);
    const view = new DataView(bytes.buffer);

    bytes.set([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]);

    view.setUint32(8, 13);
    view.setUint32(12, 0x49484452);
    view.setUint32(16, width);
    view.setUint32(20, height);

    return bytes;
}

export function jpegBytes(width = 40, height = 30): Uint8Array<ArrayBuffer> {
    const frame = [0xff, 0xc0, 0, 11, 8, height >> 8, height & 0xff, width >> 8, width & 0xff, 1, 1, 0x11, 0];
    const scan = [0xff, 0xda, 0, 8, 1, 1, 0, 0, 0x3f, 0];

    return new Uint8Array([0xff, 0xd8, ...frame, ...scan, 0x2a, 0xff, 0xd9]);
}

export function webpBytes(width = 40, height = 30): Uint8Array<ArrayBuffer> {
    const bytes = new Uint8Array(30);
    const view = new DataView(bytes.buffer);

    bytes.set(new TextEncoder().encode('RIFF'));
    bytes.set(new TextEncoder().encode('WEBPVP8 '), 8);

    view.setUint32(4, 22, true);
    view.setUint32(16, 10, true);

    bytes.set([0x10, 0, 0, 0x9d, 0x01, 0x2a], 20);

    view.setUint16(26, width, true);
    view.setUint16(28, height, true);

    return bytes;
}
