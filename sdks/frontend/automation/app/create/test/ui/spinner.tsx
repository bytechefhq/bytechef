import type {ComponentProps} from 'react';

export function Spinner(props: ComponentProps<'svg'>) {
    return <svg aria-label="Loading" role="status" {...props} />;
}
