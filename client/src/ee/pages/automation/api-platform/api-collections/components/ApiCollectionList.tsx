import {ApiCollection, Tag} from '@/ee/shared/middleware/automation/api-platform';
import {useEffect, useState} from 'react';

import ApiCollectionListItem from './ApiCollectionListItem';
import ApiCollectionSheet from './ApiCollectionSheet';

interface ApiCollectionListEntryProps {
    apiCollection: ApiCollection;
    arrived: boolean;
    tags?: Tag[];
}

const ApiCollectionListEntry = ({apiCollection, arrived, tags}: ApiCollectionListEntryProps) => {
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
                <ApiCollectionSheet apiCollection={apiCollection} onOpenChange={setSheetOpen} open={sheetOpen} />
            )}
        </>
    );
};

interface ApiCollectionListProps {
    apiCollections: ApiCollection[];
    arrivedApiCollectionId?: string;
    tags?: Tag[];
}

const ApiCollectionList = ({apiCollections, arrivedApiCollectionId, tags}: ApiCollectionListProps) => {
    return (
        <>
            {apiCollections.map((apiCollection) => (
                <ApiCollectionListEntry
                    apiCollection={apiCollection}
                    arrived={String(apiCollection.id) === arrivedApiCollectionId}
                    key={apiCollection.id}
                    tags={tags}
                />
            ))}
        </>
    );
};

export default ApiCollectionList;
