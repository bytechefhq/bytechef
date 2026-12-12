import Button from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import BetaBadge from '@/shared/components/BetaBadge';
import CopilotIconButton from '@/shared/components/copilot/CopilotIconButton';
import {LayoutGridIcon, XIcon} from 'lucide-react';

interface DataStreamHeaderProps {
    copilotEnabled?: boolean;
    onClose?: () => void;
    onCopilotClick?: () => void;
    onToggleEditor?: (showDataStream: boolean) => void;
}

const DataStreamHeader = ({copilotEnabled, onClose, onCopilotClick, onToggleEditor}: DataStreamHeaderProps) => (
    <div className="flex items-center justify-between p-4">
        <div className="flex items-center gap-2">
            <span className="text-lg font-semibold">Data Stream Editor</span>

            <BetaBadge />
        </div>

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

            {copilotEnabled && onCopilotClick && <CopilotIconButton onClick={onCopilotClick} />}

            {onClose && (
                <Button icon={<XIcon />} onClick={onClose} size="icon" title="Close the canvas" variant="ghost" />
            )}
        </div>
    </div>
);

export default DataStreamHeader;
