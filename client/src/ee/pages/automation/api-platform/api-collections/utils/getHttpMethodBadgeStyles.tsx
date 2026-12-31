import {CloudDownloadIcon, FolderSyncIcon, SendToBackIcon, Trash2Icon, UploadIcon} from 'lucide-react';
import {ReactElement} from 'react';

interface HttpMethodBadgeStylesI {
    icon?: ReactElement;
    colorClassName: string;
}

export const getHttpMethodBadgeStyles = (method?: string): HttpMethodBadgeStylesI => {
    switch (method) {
        case 'GET':
            return {
                colorClassName: 'bg-surface-brand-secondary text-content-brand-primary',
                icon: <CloudDownloadIcon className="size-3" />,
            };
        case 'POST':
            return {
                colorClassName: 'bg-surface-success-secondary text-content-success-primary',
                icon: <UploadIcon className="size-3" />,
            };
        case 'PUT':
            return {
                colorClassName: 'bg-surface-warning-secondary text-content-warning-primary',
                icon: <SendToBackIcon className="size-3" />,
            };
        case 'PATCH':
            return {
                colorClassName: 'bg-orange-50 text-orange-700 dark:bg-orange-950 dark:text-orange-400',
                icon: <FolderSyncIcon className="size-3" />,
            };
        case 'DELETE':
            return {
                colorClassName: 'bg-surface-destructive-secondary text-content-destructive-primary',
                icon: <Trash2Icon className="size-3" />,
            };
        default:
            return {colorClassName: '', icon: undefined};
    }
};
