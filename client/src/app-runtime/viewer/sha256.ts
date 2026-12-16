const INITIAL_STATE = [0x6a09e667, 0xbb67ae85, 0x3c6ef372, 0xa54ff53a, 0x510e527f, 0x9b05688c, 0x1f83d9ab, 0x5be0cd19];

const ROUND_CONSTANTS = createRoundConstants();

export function createSha256(text: string): Uint8Array {
    const bytes = new TextEncoder().encode(text);

    const paddedLength = Math.ceil((bytes.length + 9) / 64) * 64;

    const paddedBytes = new Uint8Array(paddedLength);

    paddedBytes.set(bytes);
    paddedBytes[bytes.length] = 0x80;

    const view = new DataView(paddedBytes.buffer);

    view.setUint32(paddedLength - 8, Math.floor((bytes.length * 8) / 2 ** 32));
    view.setUint32(paddedLength - 4, (bytes.length * 8) >>> 0);

    const state = Uint32Array.from(INITIAL_STATE);

    const words = new Uint32Array(64);

    for (let blockOffset = 0; blockOffset < paddedLength; blockOffset += 64) {
        addBlock(state, words, view, blockOffset);
    }

    const digest = new Uint8Array(32);

    const digestView = new DataView(digest.buffer);

    state.forEach((word, index) => digestView.setUint32(index * 4, word));

    return digest;
}

export function toBase64(bytes: Uint8Array) {
    return btoa(String.fromCharCode(...bytes));
}

export function toHex(bytes: Uint8Array) {
    return [...bytes].map((byte) => byte.toString(16).padStart(2, '0')).join('');
}

function addBlock(state: Uint32Array, words: Uint32Array, view: DataView, blockOffset: number) {
    for (let index = 0; index < 16; index++) {
        words[index] = view.getUint32(blockOffset + index * 4);
    }

    for (let index = 16; index < 64; index++) {
        const word15 = words[index - 15];
        const word2 = words[index - 2];

        const sigma0 = rotate(word15, 7) ^ rotate(word15, 18) ^ (word15 >>> 3);
        const sigma1 = rotate(word2, 17) ^ rotate(word2, 19) ^ (word2 >>> 10);

        words[index] = words[index - 16] + sigma0 + words[index - 7] + sigma1;
    }

    let [a, b, c, d, e, f, g, h] = state;

    for (let index = 0; index < 64; index++) {
        const sum1 = rotate(e, 6) ^ rotate(e, 11) ^ rotate(e, 25);
        const choice = (e & f) ^ (~e & g);
        const temporary1 = (h + sum1 + choice + ROUND_CONSTANTS[index] + words[index]) | 0;
        const sum0 = rotate(a, 2) ^ rotate(a, 13) ^ rotate(a, 22);
        const majority = (a & b) ^ (a & c) ^ (b & c);

        h = g;
        g = f;
        f = e;
        e = (d + temporary1) | 0;
        d = c;
        c = b;
        b = a;
        a = (temporary1 + sum0 + majority) | 0;
    }

    [a, b, c, d, e, f, g, h].forEach((word, index) => {
        state[index] += word;
    });
}

function createRoundConstants() {
    const constants: number[] = [];

    for (let candidate = 2; constants.length < 64; candidate++) {
        if (isPrime(candidate)) {
            const cubeRoot = Math.cbrt(candidate);

            constants.push(((cubeRoot - Math.floor(cubeRoot)) * 2 ** 32) >>> 0);
        }
    }

    return Uint32Array.from(constants);
}

function isPrime(candidate: number) {
    for (let divisor = 2; divisor * divisor <= candidate; divisor++) {
        if (candidate % divisor === 0) {
            return false;
        }
    }

    return true;
}

function rotate(word: number, count: number) {
    return (word >>> count) | (word << (32 - count));
}
