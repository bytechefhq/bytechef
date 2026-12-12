import {ApiCollection, Tag} from '@/ee/shared/middleware/automation/api-platform';
import {useState} from 'react';

import ApiCollectionListItem from './ApiCollectionListItem';
import ApiCollectionSheet from './ApiCollectionSheet';

interface ApiCollectionListEntryProps {
    apiCollection: ApiCollection;
    tags?: Tag[];
}

const ApiCollectionListEntry = ({apiCollection, tags}: ApiCollectionListEntryProps) => {
    const [sheetOpen, setSheetOpen] = useState(false);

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

const ApiCollectionList = ({apiCollections, tags}: {apiCollections: ApiCollection[]; tags?: Tag[]}) => {
    return (
        <>
            {apiCollections.map((apiCollection) => (
                <ApiCollectionListEntry apiCollection={apiCollection} key={apiCollection.id} tags={tags} />
            ))}
        </>
    );
};

export default ApiCollectionList;
