const HASH_PRIME = 0x01000193;
const HASH_START = 0x811c9dc5;
const STEP = 0x6d2b79f5;
const WORD_SIZE = 4_294_967_296;

export type RandomType = () => number;

export function createRandom(...seeds: (number | string)[]): RandomType {
    let state = toHash(JSON.stringify(seeds));

    return () => {
        state = (state + STEP) | 0;

        let mixed = Math.imul(state ^ (state >>> 15), 1 | state);

        mixed = (mixed + Math.imul(mixed ^ (mixed >>> 7), 61 | mixed)) ^ mixed;

        return ((mixed ^ (mixed >>> 14)) >>> 0) / WORD_SIZE;
    };
}

export function pickInteger(random: RandomType, minimum: number, maximum: number) {
    return minimum + Math.floor(random() * (maximum - minimum + 1));
}

export function shuffle<ItemType>(items: readonly ItemType[], random: RandomType): ItemType[] {
    const shuffledItems = [...items];

    for (let index = shuffledItems.length - 1; index > 0; index--) {
        const otherIndex = pickInteger(random, 0, index);

        [shuffledItems[index], shuffledItems[otherIndex]] = [shuffledItems[otherIndex], shuffledItems[index]];
    }

    return shuffledItems;
}

function toHash(text: string) {
    let hash = HASH_START;

    for (let index = 0; index < text.length; index++) {
        hash = Math.imul(hash ^ text.charCodeAt(index), HASH_PRIME);
    }

    return hash;
}
