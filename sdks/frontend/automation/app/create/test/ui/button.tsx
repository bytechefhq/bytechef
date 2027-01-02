import {cloneElement, type ComponentProps, type ReactElement} from 'react';

interface ButtonProps extends ComponentProps<'button'> {
    asChild?: boolean;
    size?: string;
    variant?: string;
}

export function Button({asChild, children, size: _size, variant: _variant, ...props}: ButtonProps) {
    return asChild ? cloneElement(children as ReactElement, props) : <button {...props}>{children}</button>;
}
