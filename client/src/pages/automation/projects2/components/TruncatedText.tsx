import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {useRef, useState} from 'react';
import {twMerge} from 'tailwind-merge';

interface TruncatedTextProps {
    className?: string;
    text: string;
}

const TruncatedText = ({className, text}: TruncatedTextProps) => {
    const [open, setOpen] = useState(false);

    const textRef = useRef<HTMLDivElement>(null);

    const handleOpenChange = (nextOpen: boolean) => {
        const textElement = textRef.current;

        setOpen(nextOpen && !!textElement && textElement.scrollWidth > textElement.clientWidth);
    };

    return (
        <Tooltip onOpenChange={handleOpenChange} open={open}>
            <TooltipTrigger asChild>
                <div className={twMerge('truncate', className)} ref={textRef}>
                    {text}
                </div>
            </TooltipTrigger>

            <TooltipContent>{text}</TooltipContent>
        </Tooltip>
    );
};

export default TruncatedText;
