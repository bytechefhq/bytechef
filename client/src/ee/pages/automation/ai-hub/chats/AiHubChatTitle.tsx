import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {useRef, useState} from 'react';
import {twMerge} from 'tailwind-merge';

interface AiHubChatTitleProps {
    className?: string;
    title: string;
}

const AiHubChatTitle = ({className, title}: AiHubChatTitleProps) => {
    const [tooltipOpen, setTooltipOpen] = useState(false);

    const titleRef = useRef<HTMLSpanElement>(null);

    const handleTooltipOpenChange = (open: boolean) => {
        const element = titleRef.current;

        setTooltipOpen(open && !!element && element.scrollWidth > element.clientWidth);
    };

    return (
        <Tooltip onOpenChange={handleTooltipOpenChange} open={tooltipOpen}>
            <TooltipTrigger asChild>
                <span className={twMerge('truncate', className)} ref={titleRef}>
                    {title}
                </span>
            </TooltipTrigger>

            <TooltipContent side="right">{title}</TooltipContent>
        </Tooltip>
    );
};

export default AiHubChatTitle;
