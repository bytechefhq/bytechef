export interface FromAiExpressionParamsI {
    arrayName?: string;
    defaultValue?: unknown;
    description?: string;
    itemType?: string;
    name: string;
    options?: Array<{value?: unknown}> | null;
    required?: boolean;
    type: string;
}

const FORBIDDEN_FORMULA_TEXT_PATTERN =
    /[\n\r\u0085\u2028\u2029]|\$\{|\bT\s*\(|\.\s*\w+\s*\(|\bnew\s+[\w.]+(?:<[^>]*>)?\s*[[(]/;

const ITEM_TYPES = new Set(['BOOLEAN', 'DATE', 'DATE_TIME', 'INTEGER', 'NUMBER', 'OBJECT', 'STRING', 'TIME']);

function isFormulaText(text: string): boolean {
    return !FORBIDDEN_FORMULA_TEXT_PATTERN.test(text);
}

function toFormulaText(text: string): string {
    const formulaText = text.replace(/\s+/g, ' ').trim();

    return isFormulaText(formulaText)
        ? formulaText
        : formulaText
              .replace(/[()[\]$]/g, ' ')
              .replace(/\s+/g, ' ')
              .trim();
}

export default function buildFromAiExpression({
    arrayName,
    defaultValue,
    description,
    itemType,
    name,
    options,
    required = false,
    type,
}: FromAiExpressionParamsI): string {
    const mapEntries: string[] = [];

    if (description) {
        const escapedDescription = toFormulaText(description).replace(/'/g, "''");

        mapEntries.push(`'description': '${escapedDescription}'`);
    }

    if (defaultValue !== '' && defaultValue !== null && defaultValue !== undefined) {
        const defaultValueString = String(defaultValue);

        if (!defaultValueString.startsWith('=') && isFormulaText(defaultValueString)) {
            const escapedDefault = defaultValueString.replace(/'/g, "''");

            mapEntries.push(`'defaultValue': '${escapedDefault}'`);
        }
    }

    const hasFormulaOptions = options?.every((option) => isFormulaText(String(option?.value ?? '')));

    if (options != null && options.length > 0 && hasFormulaOptions) {
        const optionValues = options.map((option) => `'${String(option?.value ?? '').replace(/'/g, "''")}'`).join(', ');

        mapEntries.push(`'options': {${optionValues}}`);
    }

    if (type === 'ARRAY' && itemType && ITEM_TYPES.has(itemType)) {
        mapEntries.push(`'itemType': '${itemType}'`);
    }

    mapEntries.push(`'required': ${required}`);

    const qualifiedName = arrayName ? `${arrayName}_${name}` : name;

    return `=fromAi('${qualifiedName}', '${type}', {${mapEntries.join(', ')}})`;
}
