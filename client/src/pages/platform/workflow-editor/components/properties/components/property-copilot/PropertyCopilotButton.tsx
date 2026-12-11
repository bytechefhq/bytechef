import Button from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {useHasEnabledAiProvider} from '@/shared/hooks/useHasEnabledAiProvider';
import {PropertyCopilotMode} from '@/shared/middleware/graphql-types';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {SparklesIcon} from 'lucide-react';
import {RefObject, useCallback, useEffect, useLayoutEffect, useRef, useState} from 'react';
import {createPortal} from 'react-dom';

import PropertyCopilotPopover, {PropertyCopilotExplanationType} from './PropertyCopilotPopover';
import {useExplainPropertyValue} from './useExplainPropertyValue';
import {useGeneratePropertyValue} from './useGeneratePropertyValue';

const FIX_PROMPT = 'Fix the formula so that it evaluates without errors.';

interface PropertyCopilotButtonPropsI {
    anchorRef?: RefObject<HTMLDivElement | null>;
    disabled?: boolean;
    dynamic: boolean;
    environmentId: number;
    getCurrentValue: () => string;
    mode: PropertyCopilotMode;
    onApply: (value: string) => void;
    propertyPath: string;
    propertyType?: string;
    workflowId: string;
    workflowNodeName: string;
}

const PropertyCopilotButton = ({
    anchorRef,
    disabled = false,
    dynamic,
    environmentId,
    getCurrentValue,
    mode,
    onApply,
    propertyPath,
    propertyType,
    workflowId,
    workflowNodeName,
}: PropertyCopilotButtonPropsI) => {
    const [anchorRect, setAnchorRect] = useState<DOMRect | null>(null);
    const [currentValue, setCurrentValue] = useState('');
    const [error, setError] = useState<string | null>(null);
    const [explanation, setExplanation] = useState<PropertyCopilotExplanationType | null>(null);
    const [generatedValue, setGeneratedValue] = useState<string | null>(null);
    const [open, setOpen] = useState(false);

    const generationRequestRef = useRef(0);
    const panelRef = useRef<HTMLDivElement>(null);
    const triggerRef = useRef<HTMLSpanElement>(null);

    const ai = useApplicationInfoStore((state) => state.ai);

    const {explain, isPending: isExplainPending} = useExplainPropertyValue();

    const {generate, isPending} = useGeneratePropertyValue();

    const {hasEnabledAiProvider, isPending: isAiProviderCheckPending} = useHasEnabledAiProvider();

    const aiProviderMissing = !isAiProviderCheckPending && !hasEnabledAiProvider;
    const buttonDisabled = disabled || aiProviderMissing;
    const hasCurrentValue = currentValue.trim().length > 0;

    const close = useCallback(() => {
        generationRequestRef.current += 1;

        setOpen(false);
        setError(null);
        setExplanation(null);
        setGeneratedValue(null);
    }, []);

    useEffect(() => {
        if (!open) {
            return;
        }

        const handlePointerDown = (event: MouseEvent) => {
            const target = event.target as Node;

            if (panelRef.current?.contains(target) || triggerRef.current?.contains(target)) {
                return;
            }

            close();
        };

        document.addEventListener('mousedown', handlePointerDown);

        return () => document.removeEventListener('mousedown', handlePointerDown);
    }, [close, open]);

    useLayoutEffect(() => {
        const anchor = anchorRef?.current;

        if (!open || !anchor) {
            setAnchorRect(null);

            return;
        }

        const updateRect = () => setAnchorRect(anchor.getBoundingClientRect());

        updateRect();

        window.addEventListener('resize', updateRect);
        window.addEventListener('scroll', updateRect, true);

        return () => {
            window.removeEventListener('resize', updateRect);
            window.removeEventListener('scroll', updateRect, true);
        };
    }, [anchorRef, open]);

    if (!ai.copilot.enabled) {
        return null;
    }

    const startRequest = () => {
        generationRequestRef.current += 1;

        setError(null);

        return generationRequestRef.current;
    };

    const handleGenerate = async (prompt: string) => {
        const generationRequest = startRequest();

        const latestValue = getCurrentValue();

        setCurrentValue(latestValue);

        try {
            const result = await generate({
                currentValue: latestValue.trim() ? latestValue : undefined,
                dynamic,
                environmentId,
                mode,
                prompt,
                propertyPath,
                propertyType,
                workflowId,
                workflowNodeName,
            });

            if (generationRequest !== generationRequestRef.current) {
                return;
            }

            setGeneratedValue(result.value);
            setCurrentValue(getCurrentValue());

            if (!result.valid) {
                setError(result.message ?? 'The generated value could not be validated.');
            }
        } catch (generateError) {
            if (generationRequest !== generationRequestRef.current) {
                return;
            }

            setGeneratedValue(null);
            setError(generateError instanceof Error ? generateError.message : 'Generation failed.');
        }
    };

    const handleExplain = async () => {
        const explainRequest = startRequest();

        const latestValue = getCurrentValue();

        setCurrentValue(latestValue);

        if (!latestValue.trim()) {
            setExplanation(null);

            return;
        }

        try {
            const result = await explain({
                environmentId,
                propertyPath,
                propertyType,
                value: latestValue,
                workflowId,
                workflowNodeName,
            });

            if (explainRequest !== generationRequestRef.current) {
                return;
            }

            setExplanation({error: result.error ?? null, text: result.explanation});
        } catch (explainError) {
            if (explainRequest !== generationRequestRef.current) {
                return;
            }

            setExplanation(null);
            setError(explainError instanceof Error ? explainError.message : 'Explanation failed.');
        }
    };

    const handleApply = (value: string) => {
        onApply(value);

        close();
    };

    const panel = (
        <div
            className="z-50 mt-1 w-full rounded-md border bg-popover p-2 text-popover-foreground shadow-md"
            data-property-copilot-panel=""
            ref={panelRef}
        >
            <PropertyCopilotPopover
                canExplain={mode === PropertyCopilotMode.Formula && hasCurrentValue}
                error={error}
                explainPending={isExplainPending}
                explanation={explanation}
                generatedValue={generatedValue}
                hasValue={hasCurrentValue}
                onApply={handleApply}
                onExplain={handleExplain}
                onFix={() => handleGenerate(FIX_PROMPT)}
                onGenerate={handleGenerate}
                pending={isPending}
            />
        </div>
    );

    return (
        <>
            <Tooltip>
                <TooltipTrigger asChild>
                    <span className="-my-0.5 inline-flex" ref={triggerRef}>
                        <Button
                            aria-label="Ask copilot"
                            disabled={buttonDisabled}
                            icon={<SparklesIcon />}
                            onClick={() => {
                                if (open) {
                                    close();
                                } else {
                                    setCurrentValue(getCurrentValue());
                                    setOpen(true);
                                }
                            }}
                            size="iconXs"
                            variant="ghost"
                        />
                    </span>
                </TooltipTrigger>

                <TooltipContent>
                    {aiProviderMissing
                        ? 'Enable an AI provider to use Copilot.'
                        : mode === PropertyCopilotMode.Formula
                          ? 'Generate a formula with Copilot'
                          : 'Generate a value with Copilot'}
                </TooltipContent>
            </Tooltip>

            {!buttonDisabled &&
                open &&
                (anchorRef?.current
                    ? anchorRect &&
                      createPortal(
                          <div
                              className="fixed z-50"
                              style={{
                                  left: anchorRect.left,
                                  top: anchorRect.bottom,
                                  width: anchorRect.width,
                              }}
                          >
                              {panel}
                          </div>,
                          document.body
                      )
                    : panel)}
        </>
    );
};

export default PropertyCopilotButton;
