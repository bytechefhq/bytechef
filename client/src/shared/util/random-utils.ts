export function generateRandomId(): string {
    return Array(32)
        .fill(0)
        .map(() => Math.random().toString(36).charAt(2))
        .join('');
}

export function getRandomId() {
    return new Date().getTime().toString(36) + Math.random().toString(36).slice(2);
}

// crypto.randomUUID exists only in a secure context (HTTPS or localhost), so self-hosted installs over plain HTTP
// need the getRandomValues fallback.
export function generateUuid(): string {
    if (typeof crypto.randomUUID === 'function') {
        return crypto.randomUUID();
    }

    const bytes = crypto.getRandomValues(new Uint8Array(16));

    bytes[6] = (bytes[6] & 0x0f) | 0x40;
    bytes[8] = (bytes[8] & 0x3f) | 0x80;

    const hex = Array.from(bytes, (byte) => byte.toString(16).padStart(2, '0')).join('');

    return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
}
