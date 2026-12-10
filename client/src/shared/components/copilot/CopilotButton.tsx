import CopilotIconButton from '@/shared/components/copilot/CopilotIconButton';
import useOpenCopilot from '@/shared/components/copilot/hooks/useOpenCopilot';
import {CopilotContextParametersType, MODE, Source} from '@/shared/components/copilot/stores/useCopilotStore';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';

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

    return <CopilotIconButton ariaLabel="Ask Copilot" onClick={() => openCopilot({mode, parameters, source})} />;
};

export default CopilotButton;
