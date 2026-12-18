const OPERATION_TYPE_PATTERN = /^[A-Za-z][\w-]*\/v\d+(\/[\w-]+)?$/;

export interface WorkflowOperationI {
    componentSearchText: string;
    label: string;
    searchText: string;
    type: string;
}

export function humanizeOperationName(operationName: string): string {
    const words = operationName
        .replace(/([a-z0-9])([A-Z])/g, '$1 $2')
        .replace(/([A-Z]+)([A-Z][a-z])/g, '$1 $2')
        .split(/[\s_-]+/)
        .filter(Boolean)
        .map((word) => (/^[A-Z0-9]{2,}$/.test(word) ? word : word.toLowerCase()));

    const text = words.join(' ');

    return text.charAt(0).toUpperCase() + text.slice(1);
}

/**
 * Steps nest inside the parameters of flow controls and inside an agent's cluster elements, so the whole tree is
 * searched for nodes that carry a name and an operation type. The server sends the name of a top-level agent's elements
 * as `workflowNodeName`.
 */
export function collectOperationTypes(node: unknown, operationTypes: Set<string>) {
    if (Array.isArray(node)) {
        node.forEach((item) => collectOperationTypes(item, operationTypes));

        return;
    }

    if (typeof node !== 'object' || node === null) {
        return;
    }

    const {name, type, workflowNodeName} = node as {name?: unknown; type?: unknown; workflowNodeName?: unknown};

    if (
        typeof (name ?? workflowNodeName) === 'string' &&
        typeof type === 'string' &&
        OPERATION_TYPE_PATTERN.test(type)
    ) {
        operationTypes.add(type);
    }

    Object.values(node).forEach((value) => collectOperationTypes(value, operationTypes));
}

export function getOperation(type: string, componentTitles: Map<string, string>): WorkflowOperationI {
    const [componentName, , operationName] = type.split('/');

    const componentTitle = componentTitles.get(componentName) ?? humanizeOperationName(componentName);
    const operationTitle = operationName ? humanizeOperationName(operationName) : undefined;
    // Words stay apart in the search text: "email" must not match inside "googleMail".
    const componentSearchText = `${componentTitle} ${humanizeOperationName(componentName)}`.toLowerCase();

    return {
        componentSearchText,
        label: operationTitle ? `${componentTitle} · ${operationTitle}` : componentTitle,
        searchText: `${componentSearchText} ${operationTitle ?? ''}`.toLowerCase(),
        type,
    };
}
