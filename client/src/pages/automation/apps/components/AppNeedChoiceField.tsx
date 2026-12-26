import ComboBox from '@/components/ComboBox/ComboBox';
import {Label} from '@/components/ui/label';

export interface AppNeedChoiceItemI {
    [key: string]: string;
    label: string;
    value: string;
}

interface AppNeedChoiceFieldProps {
    disabled?: boolean;
    error?: string;
    items: AppNeedChoiceItemI[];
    label: string;
    onChange: (value: string) => void;
    value?: string;
}

const AppNeedChoiceField = ({disabled, error, items, label, onChange, value}: AppNeedChoiceFieldProps) => (
    <fieldset className="max-w-md space-y-1 border-0 p-0">
        <Label>{label}</Label>

        {error ? (
            <p className="text-sm text-content-destructive-primary" role="alert">
                {error}
            </p>
        ) : (
            <ComboBox
                aria-label={label}
                disabled={disabled}
                items={items}
                onChange={(item) => item && onChange(item.value)}
                value={value}
            />
        )}
    </fieldset>
);

export default AppNeedChoiceField;
