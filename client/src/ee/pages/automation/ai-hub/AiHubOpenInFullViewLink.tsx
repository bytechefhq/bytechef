import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {ExternalLinkIcon} from 'lucide-react';
import {Link} from 'react-router-dom';

interface AiHubOpenInFullViewLinkProps {
    to: string;
}

const AiHubOpenInFullViewLink = ({to}: AiHubOpenInFullViewLinkProps) => (
    <Tooltip>
        <TooltipTrigger asChild>
            <Link
                aria-label="Open in full view"
                className="flex size-9 items-center justify-center rounded-md text-content-neutral-primary hover:bg-surface-neutral-primary-hover"
                rel="noreferrer"
                target="_blank"
                to={to}
            >
                <ExternalLinkIcon className="size-4" />
            </Link>
        </TooltipTrigger>

        <TooltipContent>Open in full view</TooltipContent>
    </Tooltip>
);

export default AiHubOpenInFullViewLink;
