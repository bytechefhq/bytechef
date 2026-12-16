import {PropertyAllType} from '@/shared/types';

const MASKED_VALUE = '••••••••';

type FormattedPropertyType = Partial<Pick<PropertyAllType, 'controlType' | 'items' | 'options' | 'properties'>>;

function formatObject(property: FormattedPropertyType, value: object): string {
    const entries = Object.entries(value)
        .map(([key, entryValue]) => {
            const entryProperty = (property.properties?.find(({name}) => name === key) ?? {}) as FormattedPropertyType;

            return {key, text: formatParameterValue(entryProperty, entryValue)};
        })
        .filter(({text}) => text !== '');

    const nameEntry = entries.find(({key}) => key === 'name');

    if (!nameEntry) {
        return entries.map(({key, text}) => `${key}: ${text}`).join(', ');
    }

    const details = entries.filter((entry) => entry !== nameEntry).map(({text}) => text);

    return details.length > 0 ? `${nameEntry.text} (${details.join(', ')})` : nameEntry.text;
}

export default function formatParameterValue(property: FormattedPropertyType, value: unknown): string {
    if (value == null || value === '') {
        return '';
    }

    if (property.controlType === 'PASSWORD') {
        return MASKED_VALUE;
    }

    if (typeof value === 'boolean') {
        return value ? 'Yes' : 'No';
    }

    if (Array.isArray(value)) {
        const itemProperty = (property.items?.[0] ?? {}) as FormattedPropertyType;

        return value
            .map((item) =>
                formatParameterValue({...itemProperty, options: itemProperty.options ?? property.options}, item)
            )
            .filter((item) => item !== '')
            .join(', ');
    }

    if (typeof value === 'object') {
        return formatObject(property, value);
    }

    const selectedOption = property.options?.find((option) => String(option.value) === String(value));

    return selectedOption?.label || String(value);
}
