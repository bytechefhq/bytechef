import Button from '@/components/Button/Button';
import {Textarea} from '@/components/ui/textarea';
import BetaBadge from '@/shared/components/BetaBadge';
import {CircleHelpIcon, Loader2Icon, PlayIcon, SparklesIcon, WrenchIcon} from 'lucide-react';
import {useState} from 'react';

export type PropertyCopilotExplanationType = {
    error: string | null;
    text: string;
};

interface PropertyCopilotPopoverProps {
    canExplain?: boolean;
    error: string | null;
    explainPending?: boolean;
    explanation?: PropertyCopilotExplanationType | null;
    generatedValue: string | null;
    hasValue: boolean;
    onApply: (value: string) => void;
    onExplain?: () => void;
    onFix?: () => void;
    onGenerate: (prompt: string) => void;
    pending: boolean;
}

const PropertyCopilotPopover = ({
    canExplain = false,
    error,
    explainPending = false,
    explanation = null,
    generatedValue,
    hasValue,
    onApply,
    onExplain,
    onFix,
    onGenerate,
    pending,
}: PropertyCopilotPopoverProps) => {
    const [prompt, setPrompt] = useState('');

    return (
        <div className="flex w-full flex-col gap-2 p-1">
            <div className="flex items-center gap-1.5 text-xs font-medium text-content-neutral-secondary">
                <SparklesIcon className="size-3.5" />

                <span>Copilot</span>

                <BetaBadge />

                {canExplain && onExplain && (
                    <Button
                        className="ml-auto"
                        disabled={explainPending || pending}
                        icon={explainPending ? <Loader2Icon className="animate-spin" /> : <CircleHelpIcon />}
                        label="Explain"
                        onClick={onExplain}
                        size="xs"
                        variant="ghost"
                    />
                )}
            </div>

            {explanation && (
                <div className="flex flex-col gap-1 rounded-md border border-stroke-neutral-secondary bg-surface-neutral-secondary p-2">
                    <p className="max-h-40 overflow-y-auto text-sm whitespace-pre-wrap text-content-neutral-primary">
                        {explanation.text}
                    </p>

                    {explanation.error && (
                        <div className="flex items-start justify-between gap-2">
                            <span className="text-xs text-destructive">{explanation.error}</span>

                            {onFix && (
                                <Button
                                    disabled={pending}
                                    icon={<WrenchIcon />}
                                    label="Fix"
                                    onClick={onFix}
                                    size="xs"
                                    variant="outline"
                                />
                            )}
                        </div>
                    )}
                </div>
            )}

            <div className="relative rounded-md border border-input focus-within:ring-1 focus-within:ring-ring">
                <Textarea
                    className="min-h-16 resize-none border-0 bg-transparent pr-9 text-sm shadow-none focus-visible:ring-0"
                    onChange={(event) => setPrompt(event.target.value)}
                    placeholder={
                        hasValue
                            ? 'Describe a change to the current value, or a new one…'
                            : 'Finds a suitable value, or describe your own…'
                    }
                    value={prompt}
                />

                <div className="absolute right-1.5 bottom-1.5">
                    <Button
                        aria-label={pending ? 'Generating' : generatedValue !== null ? 'Regenerate' : 'Generate'}
                        disabled={pending}
                        icon={pending ? <Loader2Icon className="animate-spin" /> : <PlayIcon />}
                        onClick={() => onGenerate(prompt)}
                        size="iconXs"
                    />
                </div>
            </div>

            {error && <span className="text-xs text-destructive">{error}</span>}

            {generatedValue !== null && (
                <div className="flex flex-col gap-1 rounded-md border border-stroke-neutral-secondary bg-surface-neutral-secondary p-2">
                    <p className="max-h-40 overflow-y-auto text-sm whitespace-pre-wrap text-content-neutral-primary">
                        {generatedValue}
                    </p>

                    <div className="flex justify-end">
                        <Button onClick={() => onApply(generatedValue)} size="xs">
                            {hasValue ? 'Replace' : 'Insert'}
                        </Button>
                    </div>
                </div>
            )}
        </div>
    );
};

export default PropertyCopilotPopover;
