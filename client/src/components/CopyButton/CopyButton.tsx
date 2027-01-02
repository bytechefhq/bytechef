import Button, {type ButtonProps} from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {copyTextToClipboard} from '@/shared/util/clipboard-utils';
import {CheckIcon, CopyIcon} from 'lucide-react';
import {useEffect, useRef, useState} from 'react';
import {toast} from 'sonner';
import {twMerge} from 'tailwind-merge';

const COPIED_RESET_DELAY = 2000;

type CopyButtonIconSizeType = 'icon' | 'iconSm' | 'iconXs' | 'iconXxs';

interface CopyButtonProps {
    'aria-label'?: string;
    className?: string;
    copiedMessage?: string;
    disabled?: boolean;
    iconClassName?: string;
    label?: string;
    size?: CopyButtonIconSizeType;
    tooltip?: string;
    value: string;
    variant?: ButtonProps['variant'];
}

const CopyButton = ({
    'aria-label': ariaLabel,
    className,
    copiedMessage,
    disabled,
    iconClassName,
    label,
    size = 'icon',
    tooltip,
    value,
    variant,
}: CopyButtonProps) => {
    const [copied, setCopied] = useState(false);

    const copiedTimeoutRef = useRef<ReturnType<typeof setTimeout>>(undefined);

    const icon = copied ? (
        <CheckIcon aria-hidden="true" className="text-success" />
    ) : (
        <CopyIcon aria-hidden="true" className={iconClassName} />
    );

    const handleClick = async () => {
        const succeeded = await copyTextToClipboard(value);

        if (!succeeded) {
            toast.error('Failed to copy to clipboard.');

            return;
        }

        setCopied(true);

        if (copiedMessage) {
            toast(copiedMessage);
        }

        clearTimeout(copiedTimeoutRef.current);

        copiedTimeoutRef.current = setTimeout(() => setCopied(false), COPIED_RESET_DELAY);
    };

    const button = label ? (
        <Button
            aria-label={copied ? 'Copied' : ariaLabel}
            className={className}
            disabled={disabled}
            icon={icon}
            label={label}
            onClick={handleClick}
            type="button"
            variant={variant}
        />
    ) : (
        <Button
            aria-label={copied ? 'Copied' : (ariaLabel ?? tooltip ?? 'Copy to clipboard')}
            className={twMerge(className, copied && 'visible')}
            disabled={disabled}
            icon={icon}
            onClick={handleClick}
            size={size}
            type="button"
            variant={variant}
        />
    );

    useEffect(() => () => clearTimeout(copiedTimeoutRef.current), []);

    if (!tooltip) {
        return button;
    }

    return (
        <Tooltip>
            <TooltipTrigger asChild>{button}</TooltipTrigger>

            <TooltipContent>{ copied ? 'Copied!' : tooltip}</TooltipContent>
        </Tooltip>
    );
};

export default CopyButton;
