import {DropdownMenuItem} from '@/components/DropdownMenu/DropdownMenu';
import EEVersion from '@/shared/edition/EEVersion';
import {useIsTenantAdmin} from '@/shared/hooks/useIsTenantAdmin';
import {Building2Icon} from 'lucide-react';

interface PublishToOrganizationMenuItemProps {
    onSelect: () => void;
}

const PublishToOrganizationMenuItem = ({onSelect}: PublishToOrganizationMenuItemProps) => {
    const isTenantAdmin = useIsTenantAdmin();

    if (!isTenantAdmin) {
        return null;
    }

    return (
        <EEVersion hidden={true}>
            <DropdownMenuItem icon={<Building2Icon />} label="Publish to organization…" onSelect={onSelect} />
        </EEVersion>
    );
};

export default PublishToOrganizationMenuItem;
