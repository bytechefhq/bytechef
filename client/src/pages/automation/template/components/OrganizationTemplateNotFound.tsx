import EmptyList from '@/components/EmptyList';
import {LayoutTemplateIcon} from 'lucide-react';
import {Link, To} from 'react-router-dom';

interface OrganizationTemplateNotFoundProps {
    backLabel: string;
    backTo: To;
}

const OrganizationTemplateNotFound = ({backLabel, backTo}: OrganizationTemplateNotFoundProps) => (
    <div className="flex size-full items-center justify-center bg-surface-main p-6">
        <EmptyList
            button={
                <Link className="text-sm text-content-brand-primary hover:underline" to={backTo}>
                    {backLabel}
                </Link>
            }
            icon={<LayoutTemplateIcon className="size-10 text-content-neutral-secondary" />}
            message="It may have been unpublished."
            title="Template not found"
        />
    </div>
);

export default OrganizationTemplateNotFound;
