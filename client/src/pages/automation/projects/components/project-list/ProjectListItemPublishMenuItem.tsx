import {DropdownMenuItem} from '@/components/DropdownMenu/DropdownMenu';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {SendIcon} from 'lucide-react';

interface ProjectListItemPublishMenuItemProps {
    onClick: () => void;
    publishDisabledReason?: string;
}

const ProjectListItemPublishMenuItem = ({onClick, publishDisabledReason}: ProjectListItemPublishMenuItemProps) => (
    <Tooltip>
        <TooltipTrigger asChild>
            <span className="block">
                <DropdownMenuItem
                    aria-label="Publish Project"
                    disabled={!!publishDisabledReason}
                    icon={<SendIcon />}
                    label="Publish"
                    onSelect={onClick}
                />
            </span>
        </TooltipTrigger>

        {publishDisabledReason && <TooltipContent>{publishDisabledReason}</TooltipContent>}
    </Tooltip>
);

export default ProjectListItemPublishMenuItem;
