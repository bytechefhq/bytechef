export const DEFAULT_NAME = 'download';
export const MAXIMUM_NAME_LENGTH = 100;
export const NAME_END = /[. \p{Cs}]+$/u;

const ENDING = /\.[^. ]{1,20}$/u;
const HIDDEN_CHARACTERS = /[\u00ad\u115f\u1160\u2060\u3164\uffa0\u{e0000}-\u{e007f}]/gu;
const INVISIBLE_CHARACTERS = /[\p{Cc}\p{Cs}\u061c\u200b\u200e\u200f\u2028-\u202e\u2066-\u2069\ufeff]/gu;
const MAXIMUM_NAME_BYTES = 240;
const RESERVED_CHARACTERS = /[/\\:*?"<>|]/g;
const RESERVED_NAME = /^(?:aux|con|conin\$|conout\$|nul|prn|(?:com|lpt)[\d\u00b2\u00b3\u00b9])(?=\s*(?:\.|$))/i;
const SPACES = /\p{Zs}+/gu;
const STORED_NAME_END = /[. \u200c\u200d]+$/;
const STORED_NAME_START = /^[. \u200c\u200d]+/;
const TEXT_ENCODER = new TextEncoder();
const VISIBLE_CHARACTER = /[^\p{C}\p{Default_Ignorable_Code_Point}\p{Z}.\u2800]/u;

export function cleanName(name: string) {
    let cleanedName = name.replace(INVISIBLE_CHARACTERS, '');

    cleanedName = cleanedName.replace(RESERVED_CHARACTERS, '_');

    return cleanedName.replace(NAME_END, '');
}

export function toStoredFileName(name: string): string {
    let fileName = cleanName(name);

    fileName = fileName.replace(HIDDEN_CHARACTERS, '');
    fileName = fileName.replace(SPACES, ' ');
    fileName = fileName.replace(STORED_NAME_START, '');
    fileName = fileName.replace(STORED_NAME_END, '');

    if (!VISIBLE_CHARACTER.test(fileName)) {
        return DEFAULT_NAME;
    }

    fileName = shortenName(fileName);

    return RESERVED_NAME.test(fileName) ? shortenName(`_${fileName}`) : fileName;
}

function cutName(name: string, endingLength = 0, endingBytes = 0) {
    let byteCount = endingBytes;
    let cutLength = 0;

    for (const character of name) {
        byteCount += getByteCount(character);

        if (byteCount > MAXIMUM_NAME_BYTES || cutLength + character.length + endingLength > MAXIMUM_NAME_LENGTH) {
            break;
        }

        cutLength += character.length;
    }

    return name.slice(0, cutLength);
}

function getByteCount(text: string) {
    const bytes = TEXT_ENCODER.encode(text);

    return bytes.length;
}

function shortenName(name: string) {
    const shortName = cutName(name);

    if (shortName === name) {
        return name;
    }

    const [ending] = ENDING.exec(name) ?? [];

    if (!ending) {
        const trimmedName = shortName.replace(STORED_NAME_END, '');

        return trimmedName.replaceAll('.', '_');
    }

    const baseName = cutName(name.slice(0, -ending.length), ending.length, getByteCount(ending));

    return `${baseName.replace(STORED_NAME_END, '')}${ending}`;
}
