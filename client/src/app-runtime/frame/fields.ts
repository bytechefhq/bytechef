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
const MAXIMUM_CHOSEN_VALUES = 1000;
const MAXIMUM_CHOSEN_VALUE_LENGTH = 1000;

export function createFields(
    dom: DomFunctionsType,
    refuse: (message: string) => void,
    work: (amount: number) => boolean
) {
    const changedLists = new Set<ElementNodeI>();
    const controlledNodes = new Set<ElementNodeI>();
    const defaultValues = new Map<ElementNodeI, string | string[]>();

    const writeValue = (elementNode: ElementNodeI, value: string | string[] | undefined) => {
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

        if (
            property &&
            value !== undefined &&
            property.read(node) !== value &&
            work(value.length / CHARACTERS_PER_CHANGE)
        ) {
            property.write(node, value);
        }
    };

    const toFieldValue = (value: unknown, isMultiple: boolean) => {
        if (Array.isArray(value)) {
            const texts = value
                .slice(0, MAXIMUM_CHOSEN_VALUES)
                .filter((item): item is string => typeof item === 'string')
                .map((item) => item.slice(0, MAXIMUM_CHOSEN_VALUE_LENGTH));

            return isMultiple ? texts : texts.join(',').slice(0, MAXIMUM_FIELD_LENGTH);
        }

        if (value !== null && !['boolean', 'number', 'string'].includes(typeof value)) {
            refuse('The value of a field is not valid.');

            return '';
        }

        const text = value === null ? '' : String(value);

        if (text.length > MAXIMUM_FIELD_LENGTH) {
            refuse(`The value of a field was cut after ${MAXIMUM_FIELD_LENGTH} characters.`);
        }

        return isMultiple ? [text] : text.slice(0, MAXIMUM_FIELD_LENGTH);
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
        read: ({attributes, node, tag}: ElementNodeI) => {
            if (tag === 'select' && attributes.has('multiple')) {
                return [...dom.querySelectorAll(node, 'option')]
                    .filter((option) => dom.optionSelected.read(option))
                    .slice(0, MAXIMUM_CHOSEN_VALUES)
                    .map((option) => dom.optionValue.read(option).slice(0, MAXIMUM_CHOSEN_VALUE_LENGTH));
            }

            return dom.fieldValues.get(tag)?.read(node).slice(0, MAXIMUM_FIELD_LENGTH);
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

            const text = value ?? defaultValue;

            if (elementNode.tag !== 'select' && typeof text === 'string') {
                elementNode.fullValue = text;
            }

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

                    writeValue(elementNode, elementNode.tag === 'select' ? value : elementNode.shownValue);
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
                    writeValue(elementNode, tag === 'select' ? wantedValue : elementNode.shownValue);
                }

                if (wantedChecked !== undefined && dom.checked.read(node) !== wantedChecked) {
                    dom.checked.write(node, wantedChecked);
                }
            }
        },
    };
}
