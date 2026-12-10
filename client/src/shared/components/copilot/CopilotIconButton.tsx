import Button from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import CopilotBetaTag from '@/shared/components/copilot/CopilotBetaTag';
import {SparklesIcon} from 'lucide-react';

interface CopilotIconButtonPropsI {
    ariaLabel?: string;
    onClick: () => void;
}

const CopilotIconButton = ({ariaLabel, onClick}: CopilotIconButtonPropsI) => (
    <Tooltip>
        <TooltipTrigger asChild>
            <Button
                aria-label={ariaLabel}
                className="relative [&_svg]:size-5"
                icon={
                    <>
                        <SparklesIcon />

                        <CopilotBetaTag />
                    </>
                }
                onClick={onClick}
                size="icon"
                variant="ghost"
            />
        </TooltipTrigger>

        <TooltipContent>Open Copilot panel (Beta)</TooltipContent>
    </Tooltip>
);

export default CopilotIconButton;
