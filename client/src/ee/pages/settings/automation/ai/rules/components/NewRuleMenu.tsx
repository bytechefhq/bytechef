import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import {
    AGENT_RULES_PATHS,
    type AgentRulesLevelType,
} from '@/ee/pages/settings/automation/ai/rules/utils/agentRulesLevel';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {ChevronDownIcon, PencilIcon, SparklesIcon} from 'lucide-react';
import {useNavigate} from 'react-router-dom';

interface NewRuleMenuProps {
    level: AgentRulesLevelType;
    onWriteRuleClick: () => void;
}

const NewRuleMenu = ({level, onWriteRuleClick}: NewRuleMenuProps) => {
    const copilotEnabled = useApplicationInfoStore((state) => state.ai.copilot.enabled);

    const navigate = useNavigate();

    if (!copilotEnabled) {
        return <Button label="New Rule" onClick={onWriteRuleClick} />;
    }

    return (
        <DropdownMenu>
            <DropdownMenuTrigger asChild>
                <Button>
                    New Rule
                    <ChevronDownIcon className="ml-1 size-4" />
                </Button>
            </DropdownMenuTrigger>

            <DropdownMenuContent align="end" className="w-72">
                <DropdownMenuItem
                    className="flex flex-col items-start gap-0.5 p-3"
                    onClick={() => void navigate(`${AGENT_RULES_PATHS[level]}/new`)}
                >
                    <div className="flex items-center gap-2 font-medium">
                        <SparklesIcon className="size-4" />
                        Create With AI
                    </div>

                    <span className="ml-6 text-xs text-content-neutral-secondary">
                        Describe the rule to Copilot and confirm it before it is saved.
                    </span>
                </DropdownMenuItem>

                <DropdownMenuItem className="flex flex-col items-start gap-0.5 p-3" onClick={onWriteRuleClick}>
                    <div className="flex items-center gap-2 font-medium">
                        <PencilIcon className="size-4" />
                        Write Rule
                    </div>

                    <span className="ml-6 text-xs text-content-neutral-secondary">
                        Choose the component, tool, condition and action yourself.
                    </span>
                </DropdownMenuItem>
            </DropdownMenuContent>
        </DropdownMenu>
    );
};

export default NewRuleMenu;
