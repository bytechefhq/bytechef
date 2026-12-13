import {ApiCollection, Tag} from '@/ee/shared/middleware/automation/api-platform';
import {useEffect, useState} from 'react';

import ApiCollectionListItem from './ApiCollectionListItem';
import ApiCollectionSheet from './ApiCollectionSheet';

interface ApiCollectionListEntryProps {
    apiCollection: ApiCollection;
    arrived: boolean;
    arrivedEndpointId?: number;
    tags?: Tag[];
}

const ApiCollectionListEntry = ({apiCollection, arrived, arrivedEndpointId, tags}: ApiCollectionListEntryProps) => {
    const [sheetOpen, setSheetOpen] = useState(false);

    useEffect(() => {
        if (arrived) {
            setSheetOpen(true);
        }
    }, [arrived]);

    return (
        <>
            <ApiCollectionListItem
                apiCollection={apiCollection}
                onSelect={() => setSheetOpen(true)}
                selected={sheetOpen}
                tags={tags}
            />

            {sheetOpen && (
                <ApiCollectionSheet
                    apiCollection={apiCollection}
                    arrivedEndpointId={arrivedEndpointId}
                    onOpenChange={setSheetOpen}
                    open={sheetOpen}
                />
            )}
        </>
    );
};

interface ApiCollectionListProps {
    apiCollections: ApiCollection[];
    arrivedApiCollectionId?: string;
    arrivedEndpointId?: number;
    tags?: Tag[];
}

const ApiCollectionList = ({
    apiCollections,
    arrivedApiCollectionId,
    arrivedEndpointId,
    tags,
}: ApiCollectionListProps) => {
    return (
        <>
            {apiCollections.map((apiCollection) => (
                <ApiCollectionListEntry
                    apiCollection={apiCollection}
                    arrived={String(apiCollection.id) === arrivedApiCollectionId}
                    arrivedEndpointId={arrivedEndpointId}
                    key={apiCollection.id}
                    tags={tags}
                />
            ))}
        </>
    );
};

export default ApiCollectionList;
