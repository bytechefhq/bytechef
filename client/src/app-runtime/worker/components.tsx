import {
    type ButtonHTMLAttributes,
    type InputHTMLAttributes,
    type MouseEvent,
    type ReactNode,
    type Ref,
    type SelectHTMLAttributes,
    type TextareaHTMLAttributes,
    useEffect,
    useId,
    useState,
} from 'react';

import {WRONG_ADDRESS_MESSAGE, parseLinkAddress} from '../shared/linkAddress';
import {type ContentType, sendDownload, toDownloadContent} from './downloads';
import {getErrorMessage, reportError} from './errors';
import {toLabel, toSentValue} from './links';

type ButtonVariantType = 'danger' | 'ghost' | 'primary' | 'secondary';

interface FieldProps {
    error?: ReactNode;
    hint?: ReactNode;
    label: ReactNode;
}

interface FieldFrameProps extends FieldProps {
    children: ReactNode;
    id: string;
}

interface TableColumnI {
    align?: 'center' | 'left' | 'right';
    key: string;
    render?: (row: Record<string, unknown>) => ReactNode;
    title: ReactNode;
}

interface LabelValueI {
    label: string;
    value: number | string;
}

const MISTAKEN_ADDRESS_PATTERN = /^(\/[^/\s]|\.{1,2}\/|#\w|\?\w+=)/;

const FieldFrame = ({children, error, hint, id, label}: FieldFrameProps) => (
    <div className="app-field">
        <label htmlFor={id}>{label}</label>

        {children}

        {hint && <small>{hint}</small>}

        {error && (
            <small className="app-field-error" role="alert">
                {error}
            </small>
        )}
    </div>
);

export const Alert = ({
    children,
    title,
    tone = 'info',
}: {
    children?: ReactNode;
    title?: ReactNode;
    tone?: 'error' | 'info' | 'success' | 'warning';
}) => (
    <div className={`app-alert app-${tone}`} role={tone === 'error' ? 'alert' : 'status'}>
        {title && <strong>{title}</strong>}

        <div>{children}</div>
    </div>
);

export const Badge = ({
    children,
    tone = 'neutral',
}: {
    children?: ReactNode;
    tone?: 'error' | 'info' | 'neutral' | 'success' | 'warning';
}) => <span className={`app-badge app-${tone}`}>{children}</span>;

export const Button = ({
    children,
    type = 'button',
    variant = 'primary',
    ...buttonProps
}: {
    ref?: Ref<HTMLButtonElement>;
    variant?: ButtonVariantType;
} & ButtonHTMLAttributes<HTMLButtonElement>) => (
    <button {...buttonProps} className={`app-button app-${variant}`} type={type}>
        {children}
    </button>
);

export const Card = ({actions, children, title}: {actions?: ReactNode; children?: ReactNode; title?: ReactNode}) => (
    <section className="app-card">
        {(title || actions) && (
            <header>
                <h2>{title}</h2>

                {actions}
            </header>
        )}

        {children}
    </section>
);

export const Checkbox = ({
    id,
    label,
    ...inputProps
}: {label: ReactNode; ref?: Ref<HTMLInputElement>} & InputHTMLAttributes<HTMLInputElement>) => {
    const generatedId = useId();

    const inputId = id || generatedId;

    return (
        <div className="app-checkbox">
            <input {...inputProps} id={inputId} type="checkbox" />

            <label htmlFor={inputId}>{label}</label>
        </div>
    );
};

export const Columns = ({children, count = 2}: {children?: ReactNode; count?: number}) => (
    <div className="app-columns" style={{gridTemplateColumns: `repeat(${count}, minmax(0, 1fr))`}}>
        {children}
    </div>
);

export const Dialog = ({
    actions,
    children,
    onClose,
    open,
    title,
}: {
    actions?: ReactNode;
    children?: ReactNode;
    onClose?: () => void;
    open: boolean;
    title: ReactNode;
}) => {
    const titleId = useId();

    if (!open) {
        return null;
    }

    return (
        <div className="app-backdrop" onClick={() => onClose?.()}>
            <div
                aria-labelledby={titleId}
                aria-modal="true"
                className="app-dialog"
                onClick={(event) => event.stopPropagation()}
                role="dialog"
            >
                <header>
                    <h2 id={titleId}>{title}</h2>

                    <button
                        aria-label="Close"
                        className="app-button app-ghost"
                        onClick={() => onClose?.()}
                        type="button"
                    >
                        ×
                    </button>
                </header>

                {children}

                {actions && <footer className="app-row">{actions}</footer>}
            </div>
        </div>
    );
};

export const DownloadButton = ({
    children,
    disabled,
    fileName,
    getContent,
    variant = 'secondary',
}: {
    children?: ReactNode;
    disabled?: boolean;
    fileName: string;
    getContent: () => ContentType | Promise<ContentType>;
    variant?: ButtonVariantType;
}) => {
    const [errorMessage, setErrorMessage] = useState('');
    const [isPreparing, setIsPreparing] = useState(false);

    const prepareContent = async () => {
        try {
            return toDownloadContent(fileName, await getContent());
        } catch (error) {
            reportError(error, 'event');

            throw error;
        }
    };

    const handleClick = async () => {
        if (isPreparing) {
            return;
        }

        setErrorMessage('');
        setIsPreparing(true);

        try {
            await sendDownload(await prepareContent());
        } catch (error) {
            setErrorMessage(getErrorMessage(error));
        } finally {
            setIsPreparing(false);
        }
    };

    return (
        <>
            <Button
                aria-busy={isPreparing || undefined}
                aria-disabled={isPreparing || undefined}
                disabled={disabled}
                onClick={() => void handleClick()}
                variant={variant}
            >
                {children}
            </Button>

            {errorMessage && (
                <small className="app-field-error" role="alert">
                    {errorMessage}
                </small>
            )}
        </>
    );
};

export const Form = ({children, onSubmit}: {children?: ReactNode; onSubmit?: (event: unknown) => void}) => (
    <form className="app-stack" onSubmit={(event) => onSubmit?.(event)}>
        {children}
    </form>
);

export const Input = ({
    error,
    hint,
    id,
    label,
    ...inputProps
}: FieldProps & {ref?: Ref<HTMLInputElement>} & InputHTMLAttributes<HTMLInputElement>) => {
    const generatedId = useId();

    const inputId = id || generatedId;

    return (
        <FieldFrame error={error} hint={hint} id={inputId} label={label}>
            <input {...inputProps} aria-invalid={error ? true : undefined} id={inputId} />
        </FieldFrame>
    );
};

export const Link = ({children, href}: {children?: ReactNode; href?: null | string}) => {
    const address = typeof href === 'string' ? href : '';

    const isMistake = MISTAKEN_ADDRESS_PATTERN.test(address);
    const text = children === 0 ? children : children || address;

    useEffect(() => {
        if (isMistake) {
            reportError(new Error(WRONG_ADDRESS_MESSAGE), 'render');
        }
    }, [isMistake]);

    if (!parseLinkAddress(address)) {
        return <>{text}</>;
    }

    const linkProps = {
        className: 'app-link',
        linkAddress: address,
        onClick: (event: MouseEvent) => event.stopPropagation(),
        role: 'link',
        tabIndex: 0,
    };

    return <a {...linkProps}>{text}</a>;
};

export const Page = ({
    actions,
    children,
    description,
    title,
}: {
    actions?: ReactNode;
    children?: ReactNode;
    description?: ReactNode;
    title: ReactNode;
}) => (
    <main className="app-page">
        <header>
            <div>
                <h1>{title}</h1>

                {description && <p className="app-muted">{description}</p>}
            </div>

            {actions && <div className="app-row">{actions}</div>}
        </header>

        {children}
    </main>
);

export const Row = ({children, gap = 12}: {children?: ReactNode; gap?: number}) => (
    <div className="app-row" style={{gap}}>
        {children}
    </div>
);

export const Select = ({
    children,
    error,
    hint,
    id,
    label,
    options = [],
    placeholder,
    ...selectProps
}: FieldProps & {
    options?: (LabelValueI | string)[];
    placeholder?: string;
    ref?: Ref<HTMLSelectElement>;
} & SelectHTMLAttributes<HTMLSelectElement>) => {
    const generatedId = useId();

    const selectId = id || generatedId;

    return (
        <FieldFrame error={error} hint={hint} id={selectId} label={label}>
            <select {...selectProps} aria-invalid={error ? true : undefined} id={selectId}>
                {placeholder && <option value="">{placeholder}</option>}

                {options.map((option) => {
                    const {label: optionLabel, value} =
                        typeof option === 'object' ? option : {label: String(option), value: option};

                    return (
                        <option key={value} value={value}>
                            {optionLabel}
                        </option>
                    );
                })}

                {children}
            </select>
        </FieldFrame>
    );
};

export const Spinner = ({label = 'Loading'}: {label?: string}) => (
    <p className="app-muted" role="status">
        {`${label.replace(/[.…]+$/, '')}…`}
    </p>
);

export const Stack = ({children, gap = 12}: {children?: ReactNode; gap?: number}) => (
    <div className="app-stack" style={{gap}}>
        {children}
    </div>
);

export const Stat = ({label, value}: {label: ReactNode; value: ReactNode}) => (
    <div className="app-card app-stat">
        <span className="app-muted">{label}</span>

        <strong>{value}</strong>
    </div>
);

export const Table = ({
    columns,
    empty = 'Nothing here yet',
    onRowClick,
    rowKey = 'id',
    rows,
}: {
    columns: TableColumnI[];
    empty?: ReactNode;
    onRowClick?: (row: Record<string, unknown>) => void;
    rowKey?: string;
    rows: Record<string, unknown>[];
}) => {
    if (rows.length === 0) {
        return <p className="app-muted app-empty">{empty}</p>;
    }

    return (
        <div className="app-scroll">
            <table>
                <thead>
                    <tr>
                        {columns.map(({align, key, title}) => (
                            <th key={key} style={{textAlign: align}}>
                                {title}
                            </th>
                        ))}
                    </tr>
                </thead>

                <tbody>
                    {rows.map((row, index) => (
                        <tr
                            className={onRowClick && 'app-clickable'}
                            key={String(toSentValue(row[rowKey]) ?? index)}
                            onClick={onRowClick && (() => onRowClick(row))}
                        >
                            {columns.map(({align, key, render}) => (
                                <td key={key} style={{textAlign: align}}>
                                    {render ? render(row) : String(toLabel(row[key]) ?? '')}
                                </td>
                            ))}
                        </tr>
                    ))}
                </tbody>
            </table>
        </div>
    );
};

export const Tabs = ({
    onChange,
    tabs,
    value,
}: {
    onChange: (value: LabelValueI['value']) => void;
    tabs: LabelValueI[];
    value: LabelValueI['value'];
}) => (
    <div className="app-tabs" role="tablist">
        {tabs.map((tab) => (
            <button
                aria-selected={tab.value === value}
                className={tab.value === value ? 'app-active' : undefined}
                key={tab.value}
                onClick={() => onChange(tab.value)}
                role="tab"
                type="button"
            >
                {tab.label}
            </button>
        ))}
    </div>
);

export const Textarea = ({
    error,
    hint,
    id,
    label,
    ...textareaProps
}: FieldProps & {ref?: Ref<HTMLTextAreaElement>} & TextareaHTMLAttributes<HTMLTextAreaElement>) => {
    const generatedId = useId();

    const textareaId = id || generatedId;

    return (
        <FieldFrame error={error} hint={hint} id={textareaId} label={label}>
            <textarea {...textareaProps} aria-invalid={error ? true : undefined} id={textareaId} />
        </FieldFrame>
    );
};
