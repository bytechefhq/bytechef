import DatePicker from '@/components/DatePicker/DatePicker';
import DateTimePicker from '@/components/DateTimePicker/DateTimePicker';
import {FormControl, FormField, FormItem, FormMessage} from '@/components/ui/form';
import {FieldType} from '@/shared/constants';
import {TriggerFormInput} from '@/shared/middleware/automation/workflow/execution';
import {format, parseISO} from 'date-fns';
import {UseFormReturn} from 'react-hook-form';

import {FormLabelWithDescription} from './FormLabelWithDescription';

const DATE_ONLY_PATTERN = /^\d{4}-\d{2}-\d{2}$/;

const toDate = (value: unknown): Date | undefined => {
    if (!value) {
        return undefined;
    }

    const dateString = value as string;

    return DATE_ONLY_PATTERN.test(dateString) ? parseISO(dateString) : new Date(dateString);
};

interface DateTimeFieldRendererProps {
    form: UseFormReturn<Record<string, unknown>>;
    formInput: Partial<TriggerFormInput>;
    name: string;
}

export const DateTimeFieldRenderer = ({form, formInput, name}: DateTimeFieldRendererProps) => {
    const {fieldDescription, fieldLabel, fieldName, fieldType, required} = formInput;

    const label = fieldLabel || fieldName || name;

    return (
        <FormField
            control={form.control}
            name={name}
            render={({field}) => (
                <FormItem className="space-y-2">
                    <FormLabelWithDescription description={fieldDescription} label={label} required={required} />

                    <FormControl>
                        {fieldType === FieldType.DATE_PICKER ? (
                            <DatePicker
                                onChange={(date) => field.onChange(date && format(date, 'yyyy-MM-dd'))}
                                value={toDate(field.value)}
                            />
                        ) : (
                            <DateTimePicker
                                onChange={(date) => field.onChange(date?.toISOString())}
                                value={toDate(field.value)}
                            />
                        )}
                    </FormControl>

                    <FormMessage />
                </FormItem>
            )}
            rules={{required: required ? 'This field is required' : false}}
        />
    );
};
