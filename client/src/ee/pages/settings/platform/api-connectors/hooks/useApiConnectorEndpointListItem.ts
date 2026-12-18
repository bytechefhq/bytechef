import {ApiConnectorEndpoint} from '@/shared/middleware/graphql';
import {CloudDownloadIcon, FolderSyncIcon, InfoIcon, SendToBackIcon, Trash2Icon, UploadIcon} from 'lucide-react';
import {createElement, useMemo, useState} from 'react';

import {useEndpointDetailPanelStore} from '../stores/useEndpointDetailPanelStore';

interface UseApiConnectorEndpointListItemProps {
    apiConnectorEndpoint: ApiConnectorEndpoint;
    apiConnectorId: string;
    apiConnectorName: string;
    specification?: string;
}

const useApiConnectorEndpointListItem = ({
    apiConnectorEndpoint,
    apiConnectorId,
    apiConnectorName,
    specification,
}: UseApiConnectorEndpointListItemProps) => {
    const [showEditWorkflowDialog, setShowEditWorkflowDialog] = useState(false);

    const {openPanel} = useEndpointDetailPanelStore();

    const lastExecutionDate = useMemo(
        () => (apiConnectorEndpoint.lastExecutionDate ? new Date(apiConnectorEndpoint.lastExecutionDate) : undefined),
        [apiConnectorEndpoint.lastExecutionDate]
    );

    const method = apiConnectorEndpoint.httpMethod;

    const icon = useMemo(() => {
        const iconClassName = 'size-3';

        switch (method) {
            case 'GET':
                return createElement(CloudDownloadIcon, {className: iconClassName});
            case 'POST':
                return createElement(UploadIcon, {className: iconClassName});
            case 'PUT':
                return createElement(SendToBackIcon, {className: iconClassName});
            case 'PATCH':
                return createElement(FolderSyncIcon, {className: iconClassName});
            case 'DELETE':
                return createElement(Trash2Icon, {className: iconClassName});
            default:
                return createElement(InfoIcon, {className: iconClassName});
        }
    }, [method]);

    const handleClick = () => {
        openPanel(apiConnectorEndpoint, apiConnectorId, apiConnectorName, specification);
    };

    return {
        handleClick,
        icon,
        lastExecutionDate,
        method,
        setShowEditWorkflowDialog,
        showEditWorkflowDialog,
    };
};

export default useApiConnectorEndpointListItem;
