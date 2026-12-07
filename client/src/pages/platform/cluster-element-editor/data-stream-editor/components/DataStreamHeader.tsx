import Button from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import CopilotBetaTag from '@/shared/components/copilot/CopilotBetaTag';
import {LayoutGridIcon, SparklesIcon, XIcon} from 'lucide-react';

interface DataStreamHeaderProps {
    copilotEnabled?: boolean;
    onClose?: () => void;
    onCopilotClick?: () => void;
    onToggleEditor?: (showDataStream: boolean) => void;
}

const DataStreamHeader = ({copilotEnabled, onClose, onCopilotClick, onToggleEditor}: DataStreamHeaderProps) => (
    <div className="flex items-center justify-between p-4">
        <div className="text-lg font-semibold">Data Stream Editor</div>

        <div className="flex items-center gap-1">
            {onToggleEditor && (
                <div className="flex items-center gap-1 rounded-md p-0.5">
                    <Tooltip>
                        <TooltipTrigger asChild>
                            <Button
                                className="bg-surface-neutral-primary"
                                icon={<LayoutGridIcon />}
                                label="Advanced"
                                onClick={() => onToggleEditor(false)}
                                size="default"
                                variant="ghost"
                            />
                        </TooltipTrigger>

                        <TooltipContent>Switch to advanced Data Stream editor - workflow canvas</TooltipContent>
                    </Tooltip>
                </div>
            )}

            {copilotEnabled && onCopilotClick && (
                <Tooltip>
                    <TooltipTrigger asChild>
                        <Button
                            className="relative [&_svg]:size-5"
                            icon={
                                <>
                                    <SparklesIcon />

                                    <CopilotBetaTag />
                                </>
                            }
                            onClick={onCopilotClick}
                            size="icon"
                            variant="ghost"
                        />
                    </TooltipTrigger>

                    <TooltipContent>Open Copilot panel (Beta)</TooltipContent>
                </Tooltip>
            )}

            {onClose && (
                <Button icon={<XIcon />} onClick={onClose} size="icon" title="Close the canvas" variant="ghost" />
            )}
        </div>
    </div>
);

export default DataStreamHeader;
