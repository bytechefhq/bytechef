import Button from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Sheet, SheetCloseButton, SheetContent, SheetTitle} from '@/components/ui/sheet';
import CopilotBetaTag from '@/shared/components/copilot/CopilotBetaTag';
import CopilotPanel from '@/shared/components/copilot/CopilotPanel';
import {CopilotContextParametersType, Source} from '@/shared/components/copilot/stores/useCopilotStore';
import {SparklesIcon} from 'lucide-react';
import {VisuallyHidden} from 'radix-ui';
import {ReactNode} from 'react';

import useListItemDetailsSheet from './hooks/useListItemDetailsSheet';

interface ListItemDetailsSheetProps {
    children: ReactNode;
    copilotParameters?: CopilotContextParametersType;
    copilotSource?: Source;
    icon: ReactNode;
    onOpenChange: (open: boolean) => void;
    open: boolean;
    title: string;
}

const ListItemDetailsSheet = ({
    children,
    copilotParameters,
    copilotSource,
    icon,
    onOpenChange,
    open,
    title,
}: ListItemDetailsSheetProps) => {
    const {copilotEnabled, copilotPanelOpen, handleCopilotClick, handleCopilotClose, handleOpenChange} =
        useListItemDetailsSheet({copilotParameters, copilotSource, onOpenChange});

    return (
        <Sheet onOpenChange={handleOpenChange} open={open}>
            <VisuallyHidden.Root>
                <SheetTitle>{title}</SheetTitle>
            </VisuallyHidden.Root>

            <SheetContent
                className="top-3 right-4 bottom-4 flex h-auto w-fit max-w-[95vw] flex-row gap-0 rounded-md bg-surface-neutral-primary p-0 sm:max-w-[90vw]"
                onFocusOutside={(event) => event.preventDefault()}
                onPointerDownOutside={(event) => event.preventDefault()}
            >
                <div className="flex w-[min(64rem,85vw)] min-w-0 flex-col">
                    <header className="flex w-full shrink-0 items-center justify-between gap-x-3 rounded-t-md border-b border-b-border/50 p-3">
                        <div className="flex min-w-0 items-center gap-x-2">
                            {icon}

                            <strong className="truncate text-base">{title}</strong>
                        </div>

                        <div className="flex items-center gap-1">
                            {copilotEnabled && (
                                <Tooltip>
                                    <TooltipTrigger asChild>
                                        <Button
                                            aria-label="Open Copilot panel"
                                            className="relative [&_svg]:size-5"
                                            disabled={copilotPanelOpen}
                                            icon={
                                                <>
                                                    <SparklesIcon />

                                                    <CopilotBetaTag />
                                                </>
                                            }
                                            onClick={handleCopilotClick}
                                            size="icon"
                                            variant="ghost"
                                        />
                                    </TooltipTrigger>

                                    <TooltipContent>Open Copilot panel (Beta)</TooltipContent>
                                </Tooltip>
                            )}

                            <SheetCloseButton />
                        </div>
                    </header>

                    <div className="flex min-h-0 flex-1 flex-col overflow-y-auto p-3">{children}</div>
                </div>

                {copilotEnabled && (
                    <div className="shrink-0">
                        <CopilotPanel
                            className="h-full rounded-r-md"
                            onClose={handleCopilotClose}
                            open={copilotPanelOpen}
                        />
                    </div>
                )}
            </SheetContent>
        </Sheet>
    );
};

export default ListItemDetailsSheet;
