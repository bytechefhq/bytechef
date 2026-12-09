import Button from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Sheet, SheetCloseButton, SheetContent, SheetTitle} from '@/components/ui/sheet';
import CopilotPanel from '@/shared/components/copilot/CopilotPanel';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import {ServerIcon, SparklesIcon} from 'lucide-react';
import {VisuallyHidden} from 'radix-ui';

import McpServerTabs, {McpServerTabsProps} from './McpServerTabs';
import useMcpServerSheet from './hooks/useMcpServerSheet';

interface McpServerSheetProps extends McpServerTabsProps {
    copilotSource?: Source;
    onOpenChange: (open: boolean) => void;
    open: boolean;
}

const McpServerSheet = ({copilotSource, onOpenChange, open, ...mcpServerTabsProps}: McpServerSheetProps) => {
    const {mcpServer} = mcpServerTabsProps;

    const {copilotEnabled, copilotPanelOpen, handleCopilotClick, handleCopilotClose, handleOpenChange} =
        useMcpServerSheet({copilotSource, mcpServerId: mcpServer.id, onOpenChange});

    return (
        <Sheet onOpenChange={handleOpenChange} open={open}>
            <VisuallyHidden.Root>
                <SheetTitle>{mcpServer.name}</SheetTitle>
            </VisuallyHidden.Root>

            <SheetContent
                className="top-3 right-4 bottom-4 flex h-auto w-fit max-w-[95vw] flex-row gap-0 rounded-md bg-surface-neutral-primary p-0 sm:max-w-[90vw]"
                onFocusOutside={(event) => event.preventDefault()}
                onPointerDownOutside={(event) => event.preventDefault()}
            >
                <div className="flex w-[min(64rem,85vw)] min-w-0 flex-col">
                    <header className="flex w-full shrink-0 items-center justify-between gap-x-3 rounded-t-md border-b border-b-border/50 p-3">
                        <div className="flex min-w-0 items-center gap-x-2">
                            <ServerIcon className="shrink-0" />

                            <strong className="truncate text-base">{mcpServer.name}</strong>
                        </div>

                        <div className="flex items-center gap-1">
                            {copilotEnabled && (
                                <Tooltip>
                                    <TooltipTrigger asChild>
                                        <Button
                                            aria-label="Open Copilot panel"
                                            className="[&_svg]:size-5"
                                            icon={<SparklesIcon />}
                                            onClick={handleCopilotClick}
                                            size="icon"
                                            variant="ghost"
                                        />
                                    </TooltipTrigger>

                                    <TooltipContent>Open Copilot panel</TooltipContent>
                                </Tooltip>
                            )}

                            <SheetCloseButton />
                        </div>
                    </header>

                    <div className="flex min-h-0 flex-1 flex-col overflow-y-auto p-3">
                        <McpServerTabs {...mcpServerTabsProps} />
                    </div>
                </div>

                {copilotEnabled && (
                    <div className="shrink-0">
                        <CopilotPanel
                            className="h-full rounded-r-md border-l border-l-border/50"
                            onClose={handleCopilotClose}
                            open={copilotPanelOpen}
                        />
                    </div>
                )}
            </SheetContent>
        </Sheet>
    );
};

export default McpServerSheet;
