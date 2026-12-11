import {generateUuid} from '@/shared/util/random-utils';

export function generateMessageId(): string {
    return generateUuid();
}
