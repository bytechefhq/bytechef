const COLOR_COUNT = 8;
const MAXIMUM_KNOWN_COLORS = 1000;

export const OTHER_COLOR = COLOR_COUNT;

const COLORS = Array.from({length: COLOR_COUNT}, (_, color) => color);

const holdCounts = new Map<string, number>();
const knownColors = new Map<string, number>();

export function holdColors(groupName: string, keys: string[]) {
    const names = toNames(groupName, keys);

    names.forEach((name) => holdCounts.set(name, (holdCounts.get(name) || 0) + 1));

    return () => {
        for (const name of names) {
            const holdCount = holdCounts.get(name)! - 1;

            if (holdCount > 0) {
                holdCounts.set(name, holdCount);
            } else {
                holdCounts.delete(name);
            }
        }
    };
}

export function takeColors(groupName: string, keys: string[]): number[] {
    const names = toNames(groupName, keys);
    const usedColors = new Set<number>();

    const keptColors = names.map((name) => {
        const knownColor = knownColors.get(name);

        if (knownColor === undefined || usedColors.has(knownColor)) {
            return undefined;
        }

        usedColors.add(knownColor);

        return knownColor;
    });

    const colors = keptColors.map((keptColor) => {
        if (keptColor !== undefined) {
            return keptColor;
        }

        const freeColor = COLORS.find((color) => !usedColors.has(color)) ?? OTHER_COLOR;

        usedColors.add(freeColor);

        return freeColor;
    });

    rememberColors(names, colors);

    return colors;
}

function forgetOldColors() {
    for (const name of knownColors.keys()) {
        if (knownColors.size <= MAXIMUM_KNOWN_COLORS) {
            return;
        }

        if (!holdCounts.has(name)) {
            knownColors.delete(name);
        }
    }
}

function rememberColors(names: string[], colors: number[]) {
    new Set(names).forEach((name) => {
        const color = knownColors.get(name) ?? colors[names.indexOf(name)];

        knownColors.delete(name);
        knownColors.set(name, color);
    });

    forgetOldColors();
}

function toNames(groupName: string, keys: string[]) {
    return keys.map((key) => JSON.stringify([groupName, key]));
}
