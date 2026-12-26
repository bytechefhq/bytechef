import {ByteChefAppSourceDiffQuery} from '@/shared/middleware/graphql';

type ByteChefAppSourceDiffType = NonNullable<ByteChefAppSourceDiffQuery['byteChefAppSourceDiff']>;

export const toSourceDifferenceRevision = ({
    acceptedSha256,
    acceptedSourceAvailable,
    currentSha256,
}: Pick<ByteChefAppSourceDiffType, 'acceptedSha256' | 'acceptedSourceAvailable' | 'currentSha256'>) =>
    JSON.stringify([acceptedSha256, acceptedSourceAvailable, currentSha256]);
