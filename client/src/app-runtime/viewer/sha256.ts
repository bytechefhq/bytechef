const INITIAL_STATE = [0x6a09e667, 0xbb67ae85, 0x3c6ef372, 0xa54ff53a, 0x510e527f, 0x9b05688c, 0x1f83d9ab, 0x5be0cd19];

const ROUND_CONSTANTS = [
    0x428a2f98, 0x71374491, 0xb5c0fbcf, 0xe9b5dba5, 0x3956c25b, 0x59f111f1, 0x923f82a4, 0xab1c5ed5, 0xd807aa98,
    0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, 0x80deb1fe, 0x9bdc06a7, 0xc19bf174, 0xe49b69c1, 0xefbe4786,
    0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da, 0x983e5152, 0xa831c66d, 0xb00327c8,
    0xbf597fc7, 0xc6e00bf3, 0xd5a79147, 0x06ca6351, 0x14292967, 0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13,
    0x650a7354, 0x766a0abb, 0x81c2c92e, 0x92722c85, 0xa2bfe8a1, 0xa81a664b, 0xc24b8b70, 0xc76c51a3, 0xd192e819,
    0xd6990624, 0xf40e3585, 0x106aa070, 0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a,
    0x5b9cca4f, 0x682e6ff3, 0x748f82ee, 0x78a5636f, 0x84c87814, 0x8cc70208, 0x90befffa, 0xa4506ceb, 0xbef9a3f7,
    0xc67178f2,
];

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

function rotate(word: number, count: number) {
    return (word >>> count) | (word << (32 - count));
}
