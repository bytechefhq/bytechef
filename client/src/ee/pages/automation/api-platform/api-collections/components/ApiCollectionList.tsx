import {ApiCollection, Tag} from '@/ee/shared/middleware/automation/api-platform';
import ListItemDetailsSheet from '@/shared/components/list-item-details-sheet/ListItemDetailsSheet';
import {Link2Icon} from 'lucide-react';
import {useState} from 'react';

import ApiCollectionEndpointList from './ApiCollectionEndpointList';
import ApiCollectionListItem from './ApiCollectionListItem';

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
                <ListItemDetailsSheet
                    icon={<Link2Icon className="shrink-0" />}
                    onOpenChange={setSheetOpen}
                    open={sheetOpen}
                    title={apiCollection.name}
                >
                    <ApiCollectionEndpointList
                        apiCollectionEndpoints={apiCollection.endpoints}
                        apiCollectionId={apiCollection.id!}
                        collectionVersion={apiCollection.collectionVersion!}
                        contextPath={apiCollection.contextPath}
                        projectDeploymentId={apiCollection.projectDeploymentId!}
                        projectId={apiCollection.projectId}
                        projectVersion={apiCollection.projectVersion}
                    />
                </ListItemDetailsSheet>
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
