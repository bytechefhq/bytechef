import Button from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import CopilotBetaTag from '@/shared/components/copilot/CopilotBetaTag';
import useOpenCopilot from '@/shared/components/copilot/hooks/useOpenCopilot';
import {CopilotContextParametersType, MODE, Source} from '@/shared/components/copilot/stores/useCopilotStore';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {SparklesIcon} from 'lucide-react';

export interface CopilotButtonProps {
    mode?: MODE;
    parameters?: CopilotContextParametersType;
    source: Source;
}

const CopilotButton = ({mode = MODE.ASK, parameters = {}, source}: CopilotButtonProps) => {
    const copilotEnabled = useApplicationInfoStore((state) => state.ai.copilot.enabled);
    const openCopilot = useOpenCopilot();

    if (!copilotEnabled) {
        return null;
    }

    return (
        <Tooltip>
            <TooltipTrigger asChild>
                <Button
                    aria-label="Ask Copilot"
                    className="relative [&_svg]:size-5"
                    icon={
                        <>
                            <SparklesIcon />

                            <CopilotBetaTag />
                        </>
                    }
                    onClick={() => openCopilot({mode, parameters, source})}
                    size="icon"
                    variant="ghost"
                />
            </TooltipTrigger>

            <TooltipContent>Open Copilot panel (Beta)</TooltipContent>
        </Tooltip>
    );
};

export default CopilotButton;
