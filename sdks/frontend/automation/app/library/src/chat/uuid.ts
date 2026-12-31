export function generateUuid(): string {
    if (typeof crypto.randomUUID === 'function') {
        return crypto.randomUUID();
    }

    const bytes = [...crypto.getRandomValues(new Uint8Array(16))];
    const hex = bytes
        .map((byte, index) => {
            const value = index === 6 ? (byte & 0x0f) | 0x40 : index === 8 ? (byte & 0x3f) | 0x80 : byte;

            return value.toString(16).padStart(2, '0');
        })
        .join('');

    return hex.replace(/^(.{8})(.{4})(.{4})(.{4})(.{12})$/, '$1-$2-$3-$4-$5');
}
