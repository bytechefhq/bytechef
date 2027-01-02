import {PropertyAllType} from '@/shared/types';

export interface CallerOptionI {
    label: string;
    value: string;
}

const ID_OPTION: CallerOptionI = {label: 'ID', value: '${__caller.id}'};
const LOGIN_OPTION: CallerOptionI = {label: 'Login', value: '${__caller.login}'};

export function getCallerOption(value: unknown): CallerOptionI | undefined {
    return [LOGIN_OPTION, ID_OPTION].find((option) => option.value === value);
}

export function getCallerOptions({controlType, expressionEnabled, type}: PropertyAllType): CallerOptionI[] {
    if (expressionEnabled === false || controlType === 'CODE_EDITOR') {
        return [];
    }

    if (type === 'STRING') {
        return [LOGIN_OPTION, ID_OPTION];
    }

    return type === 'INTEGER' || type === 'NUMBER' ? [ID_OPTION] : [];
}
