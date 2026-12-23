import {
    ByteChefAppPublishSourceDocument,
    ByteChefAppPublishSourceQuery,
    ByteChefAppPublishSourceQueryVariables,
} from '@/shared/middleware/graphql';
import {fetcher} from '@/shared/middleware/graphqlFetcher';
import {useQueries} from '@tanstack/react-query';

export type ByteChefAppPublishSourceType = ByteChefAppPublishSourceQuery['byteChefAppPublishSource'];

export interface ByteChefAppPublishSourceStateI {
    failed: boolean;
    publishSource?: ByteChefAppPublishSourceType;
    retry: () => void;
}

export const toPublishSourceRevision = ({
    contentKey,
    publishedProjectVersion,
    publishedSourceMissing,
}: ByteChefAppPublishSourceType) => JSON.stringify([contentKey, publishedProjectVersion, publishedSourceMissing]);

const useByteChefAppPublishSources = (appIds: string[], enabled: boolean) => {
    const uniqueAppIds = enabled ? [...new Set(appIds)] : [];

    const publishSourceQueries = useQueries({
        queries: uniqueAppIds.map((appId) => {
            const variables: ByteChefAppPublishSourceQueryVariables = {appId};

            return {
                queryFn: fetcher<ByteChefAppPublishSourceQuery, ByteChefAppPublishSourceQueryVariables>(
                    ByteChefAppPublishSourceDocument,
                    variables
                ),
                queryKey: ['byteChefAppPublishSource', variables],
            };
        }),
    });

    return new Map<string, ByteChefAppPublishSourceStateI>(
        uniqueAppIds.map((appId, index) => {
            const {data, isError, refetch} = publishSourceQueries[index];

            return [
                appId,
                {
                    failed: isError,
                    publishSource: isError ? undefined : data?.byteChefAppPublishSource,
                    retry: () => void refetch(),
                },
            ];
        })
    );
};

export default useByteChefAppPublishSources;
