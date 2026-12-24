import {FIELD_TAGS, MAXIMUM_FIELD_LENGTH} from './allowlist';
import {hasValueAttribute} from './attributes';
import {type ElementNodeI, findPart, listNodes} from './nodes';

import type {DomFunctionsType} from './domFunctions';

export interface WantedValuesI {
    checked?: boolean;
    defaultChecked?: boolean;
    defaultValue?: string | string[];
    value?: string | string[];
}

const CHARACTERS_PER_COMPARISON = 100;
const CHARACTERS_PER_CHANGE = 10;

const LIMITED_TYPES = ['email', 'search', 'tel', 'text', 'url'];
const LINE_BREAK_TYPES = ['insertLineBreak', 'insertParagraph'];
const TEXT_FIELD_TAGS = ['input', 'textarea'];

export function createFields(
    dom: DomFunctionsType,
    refuse: (message: string) => void,
    work: (amount: number) => boolean
) {
    const changedLists = new Set<ElementNodeI>();
    const controlledNodes = new Set<ElementNodeI>();
    const defaultValues = new Map<ElementNodeI, string | string[]>();

    const writeValue = (elementNode: ElementNodeI, value: string | string[]) => {
        const {node, tag} = elementNode;

        if (Array.isArray(value)) {
            const chosenValues = new Set(value);

            for (const option of dom.querySelectorAll(node, 'option')) {
                const isChosen = chosenValues.has(dom.optionValue.read(option));

                if (dom.optionSelected.read(option) !== isChosen) {
                    dom.optionSelected.write(option, isChosen);
                }
            }

            return;
        }

        const property = dom.fieldValues.get(tag);

        const isEmptyChoice = tag === 'select' && value === '';

        if (
            property &&
            (isEmptyChoice || property.read(node) !== value) &&
            work(value.length / CHARACTERS_PER_CHANGE)
        ) {
            property.write(node, value);
        }
    };

    const toFieldValue = (value: unknown, isMultiple: boolean) => {
        if (Array.isArray(value)) {
            const texts = value.filter((item): item is string => typeof item === 'string');

            return isMultiple ? texts : texts.join(',');
        }

        if (value !== null && !['boolean', 'number', 'string'].includes(typeof value)) {
            refuse('The value of a field is not valid.');

            return '';
        }

        const text = value === null ? '' : String(value);

        return isMultiple ? [text] : text;
    };

    const workOnComparison = (elementNode: ElementNodeI, value: string | string[] | undefined) =>
        work(
            elementNode.tag === 'select'
                ? listNodes(elementNode).reduce((sum, node) => sum + 1 + node.textLength / CHARACTERS_PER_COMPARISON, 0)
                : 1 + (value || '').length / CHARACTERS_PER_COMPARISON
        );

    return {
        compareList: (elementNode: ElementNodeI | null) => {
            const list = elementNode && findPart(elementNode, 'select');

            if (list && controlledNodes.has(list)) {
                changedLists.add(list);
            }
        },
        forget: (elementNode: ElementNodeI) => {
            changedLists.delete(elementNode);
            controlledNodes.delete(elementNode);
            defaultValues.delete(elementNode);
        },
        isTooLong: ({childTextLength, tag, valueLength}: ElementNodeI) => {
            const length = valueLength ?? (tag === 'textarea' ? childTextLength : 0);

            const isTooLong = TEXT_FIELD_TAGS.includes(tag) && length > MAXIMUM_FIELD_LENGTH;

            if (isTooLong) {
                refuse(`A field with more than ${MAXIMUM_FIELD_LENGTH} characters can only be read.`);
            }

            return isTooLong;
        },
        measureValue: ({defaultValue, value}: Record<string, unknown>) => {
            const fieldValue = value ?? defaultValue;

            return fieldValue === undefined ? undefined : typeof fieldValue === 'string' ? fieldValue.length : 0;
        },
        read: ({attributes, node, tag}: ElementNodeI) => {
            if (tag === 'select' && attributes.has('multiple')) {
                return [...dom.querySelectorAll(node, 'option')]
                    .filter((option) => dom.optionSelected.read(option))
                    .map((option) => dom.optionValue.read(option));
            }

            return dom.fieldValues.get(tag)?.read(node);
        },
        takesInsertion: ({attributes, node, tag}: ElementNodeI, {data, dataTransfer, inputType}: InputEvent) => {
            if (!inputType.startsWith('insert') || !TEXT_FIELD_TAGS.includes(tag)) {
                return true;
            }

            const canHaveMaximum = tag === 'textarea' || LIMITED_TYPES.includes(attributes.get('type') || 'text');

            if (canHaveMaximum && Number(attributes.get('maxlength') ?? Infinity) <= MAXIMUM_FIELD_LENGTH) {
                return true;
            }

            const text =
                data ?? dataTransfer?.getData('text/plain') ?? (LINE_BREAK_TYPES.includes(inputType) ? '\n' : '');

            const selection = dom.fieldSelections.get(tag)!;

            const selectedLength =
                inputType === 'insertFromDrop'
                    ? 0
                    : (selection.end.read(node) ?? 0) - (selection.start.read(node) ?? 0);

            const addedLength = text.replace(/\r\n/g, '\n').length - selectedLength;

            return (
                addedLength <= 0 || dom.fieldValues.get(tag)!.read(node).length + addedLength <= MAXIMUM_FIELD_LENGTH
            );
        },
        toWantedValues: ({hasValues, tag}: ElementNodeI, values: Record<string, unknown>): WantedValuesI => {
            if (!FIELD_TAGS.includes(tag)) {
                return {};
            }

            const isMultiple = tag === 'select' && Boolean(values.multiple);
            const isValueText = !hasValueAttribute(tag, values.type);

            return {
                checked: tag === 'input' && values.checked !== undefined ? Boolean(values.checked) : undefined,
                defaultChecked: tag === 'input' && !hasValues && Boolean(values.defaultChecked),
                defaultValue:
                    isValueText && !hasValues && values.value === undefined && values.defaultValue !== undefined
                        ? toFieldValue(values.defaultValue, isMultiple)
                        : undefined,
                value: isValueText && values.value !== undefined ? toFieldValue(values.value, isMultiple) : undefined,
            };
        },
        update: (elementNode: ElementNodeI, wantedValues: WantedValuesI) => {
            const {checked, defaultChecked, defaultValue, value} = wantedValues;

            elementNode.wantedChecked = checked;
            elementNode.wantedValue = value;

            if (checked === undefined && value === undefined) {
                controlledNodes.delete(elementNode);
            } else {
                controlledNodes.add(elementNode);

                if (elementNode.tag === 'select') {
                    changedLists.add(elementNode);
                }
            }

            if (defaultChecked && checked === undefined) {
                dom.checked.write(elementNode.node, true);
            }

            if (defaultValue !== undefined) {
                defaultValues.set(elementNode, defaultValue);
            }
        },
        write: (acknowledgedSequence: number) => {
            for (const [elementNode, value] of defaultValues) {
                if (dom.isConnected.read(elementNode.node)) {
                    defaultValues.delete(elementNode);

                    if (!workOnComparison(elementNode, value)) {
                        return;
                    }

                    writeValue(elementNode, value);
                }
            }

            for (const elementNode of controlledNodes) {
                const {lastSequence, node, tag, wantedChecked, wantedValue} = elementNode;

                if (lastSequence > acknowledgedSequence || (tag === 'select' && !changedLists.delete(elementNode))) {
                    continue;
                }

                if (!workOnComparison(elementNode, wantedValue)) {
                    return;
                }

                if (wantedValue !== undefined) {
                    writeValue(elementNode, wantedValue);
                }

                if (wantedChecked !== undefined && dom.checked.read(node) !== wantedChecked) {
                    dom.checked.write(node, wantedChecked);
                }
            }
        },
    };
}
