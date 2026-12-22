import {DropdownMenuItem} from '@/components/DropdownMenu/DropdownMenu';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {RocketIcon} from 'lucide-react';

interface ProjectListItemNewDeploymentMenuItemProps {
    isPublished: boolean;
    onClick: () => void;
    publishDisabledReason?: string;
}

const ProjectListItemNewDeploymentMenuItem = ({
    isPublished,
    onClick,
    publishDisabledReason,
}: ProjectListItemNewDeploymentMenuItemProps) => {
    const disabledReason =
        publishDisabledReason || (isPublished ? undefined : 'Publish the project before deploying it.');

    return (
        <Tooltip>
            <TooltipTrigger asChild>
                <span className="block">
                    <DropdownMenuItem
                        aria-label="New Deployment"
                        disabled={!!disabledReason}
                        icon={<RocketIcon />}
                        label="New Deployment"
                        onSelect={onClick}
                    />
                </span>
            </TooltipTrigger>

            {disabledReason && <TooltipContent>{disabledReason}</TooltipContent>}
        </Tooltip>
    );
};

export default ProjectListItemNewDeploymentMenuItem;
