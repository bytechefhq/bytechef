import {type DataSyncQuery} from '@/shared/middleware/graphql';
import {type QueryClient} from '@tanstack/react-query';

type CachedDataSyncType = NonNullable<DataSyncQuery['dataSync']>;

export default function updateCachedDataSync(
    queryClient: QueryClient,
    dataSyncId: string,
    update: (dataSync: CachedDataSyncType) => CachedDataSyncType
) {
    queryClient.setQueryData<DataSyncQuery>(['dataSync', {id: dataSyncId}], (current) =>
        current?.dataSync ? {...current, dataSync: update(current.dataSync)} : current
    );
}

export function updateCachedDataSyncElement(
    queryClient: QueryClient,
    dataSyncId: string,
    elementId: string,
    values: {connectionId: string | null; parameters: Record<string, unknown>}
) {
    updateCachedDataSync(queryClient, dataSyncId, (dataSync) => ({
        ...dataSync,
        elements: dataSync.elements.map((element) => (element.id === elementId ? {...element, ...values} : element)),
    }));
}
