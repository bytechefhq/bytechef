import {ApiCollection} from '@/ee/shared/middleware/automation/api-platform';
import ListItemDetailsSheet from '@/shared/components/list-item-details-sheet/ListItemDetailsSheet';
import {Link2Icon} from 'lucide-react';

import ApiCollectionEndpointList from './ApiCollectionEndpointList';

interface ApiCollectionSheetProps {
    apiCollection: ApiCollection;
    arrivedEndpointId?: number;
    onOpenChange: (open: boolean) => void;
    open: boolean;
}

const ApiCollectionSheet = ({apiCollection, arrivedEndpointId, onOpenChange, open}: ApiCollectionSheetProps) => (
    <ListItemDetailsSheet
        icon={<Link2Icon className="shrink-0" />}
        onOpenChange={onOpenChange}
        open={open}
        title={apiCollection.name}
    >
        <ApiCollectionEndpointList
            apiCollectionEndpoints={apiCollection.endpoints}
            apiCollectionId={apiCollection.id!}
            arrivedEndpointId={arrivedEndpointId}
            collectionVersion={apiCollection.collectionVersion!}
            contextPath={apiCollection.contextPath}
            projectDeploymentId={apiCollection.projectDeploymentId!}
            projectId={apiCollection.projectId}
            projectVersion={apiCollection.projectVersion}
        />
    </ListItemDetailsSheet>
);

export default ApiCollectionSheet;
