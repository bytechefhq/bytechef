import {BytechefAppError} from './errors';

export function encodePathSegment(segment: unknown, message: string): string {
    if (typeof segment !== 'string' || segment === '' || segment === '.' || segment === '..') {
        throw new BytechefAppError('INVALID_PATH', message);
    }

    return encodeURIComponent(segment);
}
