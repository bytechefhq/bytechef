import {PlugIcon} from 'lucide-react';
import InlineSVG from 'react-inlinesvg';
import {twMerge} from 'tailwind-merge';

interface ToolComponentIconProps {
    className?: string;
    icon?: string;
}

const ToolComponentIcon = ({className, icon}: ToolComponentIconProps) => {
    const fallbackIcon = (
        <PlugIcon aria-hidden className={twMerge('shrink-0 text-content-neutral-secondary', className)} />
    );

    if (!icon) {
        return fallbackIcon;
    }

    return (
        <InlineSVG aria-hidden className={twMerge('shrink-0', className)} loader={fallbackIcon} src={icon}>
            {fallbackIcon}
        </InlineSVG>
    );
};

export default ToolComponentIcon;
