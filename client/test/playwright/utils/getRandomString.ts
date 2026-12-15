import {v4 as uuidv4} from 'uuid';

export default function getRandomString(): string {
    return uuidv4();
}

export const uniqueName = (prefix: string) => `${prefix}${getRandomString().slice(0, 8)}`;
