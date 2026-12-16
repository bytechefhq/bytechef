const HIDDEN_CHARACTER_PATTERN =
    /[\p{Cc}\p{Cf}\p{Co}\p{Cn}\p{Zl}\p{Zp}\p{Default_Ignorable_Code_Point}\u00A0\u1680\u2000-\u200A\u202F\u205F\u2800\u3000]/gu;

const VISIBLE_CONTROL_CHARACTERS = new Set(['\n', '\t']);

export interface VisibleSourceI {
    hiddenCharacterCount: number;
    text: string;
}

const toCodePointMarker = (character: string) =>
    `<U+${character.codePointAt(0)!.toString(16).toUpperCase().padStart(4, '0')}>`;

export const toVisibleSource = (source: string): VisibleSourceI => {
    let hiddenCharacterCount = 0;

    const text = source.replace(HIDDEN_CHARACTER_PATTERN, (character, offset: number) => {
        if (VISIBLE_CONTROL_CHARACTERS.has(character) || (character === '\r' && source[offset + 1] === '\n')) {
            return character;
        }

        hiddenCharacterCount++;

        return toCodePointMarker(character);
    });

    return {hiddenCharacterCount, text};
};
