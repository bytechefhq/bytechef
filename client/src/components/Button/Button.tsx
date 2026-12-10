import {Button as ShadcnButton, ButtonProps as ShadcnButtonProps} from '@/components/ui/button';
import React from 'react';
import {twMerge} from 'tailwind-merge';

interface BasicProps extends Omit<ShadcnButtonProps, 'size' | 'variant'> {
    className?: string;
    icon?: React.ReactElement;
    variant?: VariantType;
}

interface LabelButtonProps extends BasicProps {
    children?: never;
    label: string;
    size?: TextSizeType;
}

interface CustomContentButtonProps extends BasicProps {
    children: React.ReactNode;
    label?: never;
    size?: TextSizeType;
}

interface IconButtonProps extends BasicProps {
    children?: never;
    icon: React.ReactElement;
    label?: never;
    size?: IconSizeType;
}

type ButtonPropsType = LabelButtonProps | CustomContentButtonProps | IconButtonProps;

type VariantType =
    'default' | 'secondary' | 'destructive' | 'destructiveGhost' | 'destructiveOutline' | 'outline' | 'ghost' | 'link';

type TextSizeType = 'lg' | 'default' | 'sm' | 'xs' | 'xxs' | 'inline';
type IconSizeType = 'icon' | 'iconSm' | 'iconXs' | 'iconXxs';

const textButtonSizes: Record<TextSizeType, string> = {
    lg: 'h-10 px-8 py-2',
    // eslint-disable-next-line sort-keys
    default: 'h-9 px-4 py-2',
    sm: 'h-8 px-3 py-2 text-xs',
    xs: 'h-6 px-2 py-1 text-xs gap-1',
    xxs: 'h-5 px-1.5 py-0.5 text-xs gap-1 [&_svg]:size-3',
    // eslint-disable-next-line sort-keys
    inline: 'h-auto gap-0 px-0 py-0 align-baseline text-[length:inherit]',
};

const iconButtonSizes: Record<IconSizeType, string> = {
    icon: 'size-9 p-2.5',
    iconSm: 'size-8 p-2',
    iconXs: 'size-6 p-1',
    iconXxs: 'size-5 p-1 [&_svg]:size-3',
};

const variants: Record<VariantType, string> = {
    default:
        'bg-surface-brand-primary hover:bg-surface-brand-primary-hover active:bg-surface-brand-primary-active text-content-onbrand',
    secondary:
        'bg-surface-neutral-secondary hover:bg-surface-neutral-secondary-hover active:bg-surface-brand-secondary text-content-neutral-primary active:text-content-brand-primary',
    // eslint-disable-next-line sort-keys
    destructive:
        'bg-surface-destructive-primary hover:bg-surface-destructive-primary-hover active:bg-surface-destructive-primary-active text-content-onsurface-primary',
    destructiveGhost:
        'bg-transparent hover:bg-surface-destructive-secondary-hover text-content-destructive-primary active:bg-surface-destructive-secondary-active',
    destructiveOutline:
        'bg-transparent border border-stroke-onsurface-primary/70 text-content-onsurface-primary hover:border-stroke-onsurface-primary hover:bg-transparent',
    outline:
        'bg-surface-neutral-primary border border-stroke-neutral-secondary text-content-neutral-primary hover:bg-surface-neutral-primary-hover hover:border-stroke-neutral-secondary hover:text-content-neutral-primary dark:hover:bg-surface-neutral-primary-hover active:bg-surface-brand-secondary active:border-stroke-brand-secondary active:text-content-brand-primary',
    // eslint-disable-next-line sort-keys
    ghost: 'bg-transparent text-content-neutral-primary hover:bg-surface-neutral-primary-hover hover:text-content-neutral-primary dark:hover:bg-surface-neutral-primary-hover active:bg-surface-brand-secondary active:text-content-brand-primary',
    link: 'bg-transparent hover:bg-transparent active:bg-transparent text-content-neutral-primary hover:text-content-neutral-primary active:text-content-brand-primary hover:underline active:underline',
};

// A solid ring: the base button's 50% ring reads at ~1.5:1 on white, under the 3:1 WCAG 1.4.11 asks of a focus cue.
const basicStyles =
    'shadow-none hover:shadow-none active:shadow-none focus-visible:ring-2 focus-visible:ring-stroke-brand-focus';

const DEFAULT_ICON_SIZE_CLASS = '[&_svg]:size-4';

const ICON_SIZES: IconSizeType[] = ['icon', 'iconSm', 'iconXs', 'iconXxs'];

const isIconSize = (size?: TextSizeType | IconSizeType): size is IconSizeType =>
    !!size && ICON_SIZES.includes(size as IconSizeType);

const HOVER_TRANSPARENT_CLASS = 'hover:bg-transparent';

const hasHoverTransparentOverride = (className?: string): boolean =>
    !!className?.split(/\s+/).includes(HOVER_TRANSPARENT_CLASS);

const Button = ({
    children,
    className,
    icon,
    label,
    size = 'default',
    variant = 'default',
    ...props
}: ButtonPropsType) => {
    const content = isIconSize(size) ? null : (label ?? children);
    const sizeClass = isIconSize(size) ? iconButtonSizes[size] : textButtonSizes[size ?? 'default'];

    const isInlineSize = size === 'inline';

    const hasOwnIconSize = sizeClass.includes('[&_svg]:size-');

    const iconSizeClass = hasOwnIconSize || isInlineSize ? '' : DEFAULT_ICON_SIZE_CLASS;

    const shadcnSize = isInlineSize || isIconSize(size) ? null : undefined;

    return (
        <ShadcnButton
            className={twMerge(
                basicStyles,
                iconSizeClass,
                sizeClass,
                variants[variant],
                className,
                hasHoverTransparentOverride(className) && 'dark:hover:bg-transparent'
            )}
            size={shadcnSize}
            {...props}
        >
            {icon}

            {content}
        </ShadcnButton>
    );
};

Button.displayName = 'Button';

export default Button;
export type {ButtonPropsType as ButtonProps};
