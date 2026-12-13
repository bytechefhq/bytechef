import Button from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {SquareArrowOutUpRightIcon} from 'lucide-react';
import {MouseEvent} from 'react';

interface OpenInButtonProps {
    label: string;
    onClick: () => void;
}

const OpenInButton = ({label, onClick}: OpenInButtonProps) => {
    const handleClick = (event: MouseEvent<HTMLButtonElement>) => {
        event.stopPropagation();

        onClick();
    };

    return (
        <Tooltip>
            <TooltipTrigger asChild>
                <Button
                    aria-label={label}
                    className="relative z-10 -ml-1.5 size-5 shrink-0 opacity-0 transition-opacity group-hover/open-in:opacity-100 focus-visible:opacity-100 [&_svg]:size-2.5 [@media(hover:none)]:opacity-100"
                    icon={<SquareArrowOutUpRightIcon className="size-2.5" />}
                    onClick={handleClick}
                    size="icon"
                    variant="ghost"
                />
            </TooltipTrigger>

            <TooltipContent>{label}</TooltipContent>
        </Tooltip>
    );
};

export default OpenInButton;
