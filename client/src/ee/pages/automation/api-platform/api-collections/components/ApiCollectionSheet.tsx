import {ApiCollection} from '@/ee/shared/middleware/automation/api-platform';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import ListItemDetailsSheet from '@/shared/components/list-item-details-sheet/ListItemDetailsSheet';
import {Link2Icon} from 'lucide-react';

import ApiCollectionEndpointList from './ApiCollectionEndpointList';
import useApiCollectionSheet from './hooks/useApiCollectionSheet';

interface ApiCollectionSheetProps {
    apiCollection: ApiCollection;
    onOpenChange: (open: boolean) => void;
    open: boolean;
}

const ApiCollectionSheet = ({apiCollection, onOpenChange, open}: ApiCollectionSheetProps) => {
    const {copilotParameters} = useApiCollectionSheet(apiCollection.id);

    return (
        <ListItemDetailsSheet
            copilotParameters={copilotParameters}
            copilotSource={Source.API_COLLECTION}
            icon={<Link2Icon className="shrink-0" />}
            onOpenChange={onOpenChange}
            open={open}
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
    );
};

export default ApiCollectionSheet;
