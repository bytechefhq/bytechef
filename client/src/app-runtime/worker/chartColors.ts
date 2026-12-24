const COLOR_COUNT = 8;

export const OTHER_COLOR = COLOR_COUNT;

const COLORS = Array.from({length: COLOR_COUNT}, (_, color) => color);

const colorsByGroup = new Map<string, Map<string, number>>();

export function takeColors(groupName: string, keys: string[]): number[] {
    const knownColors = colorsByGroup.get(groupName) || new Map<string, number>();

    colorsByGroup.set(groupName, knownColors);

    const usedColors = new Set<number>();

    const keptColors = keys.map((key) => {
        const knownColor = knownColors.get(key);

        if (knownColor === undefined || usedColors.has(knownColor)) {
            return undefined;
        }

        usedColors.add(knownColor);

        return knownColor;
    });

    return keptColors.map((keptColor, index) => {
        if (keptColor !== undefined) {
            return keptColor;
        }

        const freeColor = COLORS.find((color) => !usedColors.has(color)) ?? OTHER_COLOR;

        usedColors.add(freeColor);

        if (!knownColors.has(keys[index])) {
            knownColors.set(keys[index], freeColor);
        }

        return freeColor;
    });
}
