import RequiredMark from '@/components/RequiredMark';
import {Tooltip, TooltipContent, TooltipProvider, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Label} from '@/components/ui/label';
import {InfoIcon} from 'lucide-react';

interface ComponentRuleFieldLabelProps {
    explanation: string;
    htmlFor?: string;
    label: string;
    required?: boolean;
}

const ComponentRuleFieldLabel = ({explanation, htmlFor, label, required}: ComponentRuleFieldLabelProps) => (
    <div className="flex items-center gap-1.5">
        <span className="flex items-center">
            <Label htmlFor={htmlFor}>{label}</Label>

            {required && <RequiredMark />}
        </span>

        <TooltipProvider>
            <Tooltip>
                <TooltipTrigger asChild>
                    <button
                        aria-label={`About ${label}`}
                        className="inline-flex items-center text-muted-foreground hover:text-foreground focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 focus-visible:outline-hidden"
                        type="button"
                    >
                        <InfoIcon className="size-3.5" />
                    </button>
                </TooltipTrigger>

                <TooltipContent className="max-w-xs whitespace-pre-line">{explanation}</TooltipContent>
            </Tooltip>
        </TooltipProvider>
    </div>
);

export default ComponentRuleFieldLabel;
