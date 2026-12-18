interface ResolveNodeOperationTypeProps {
    componentName: string;
    componentVersion: number | undefined;
    currentType: string | undefined;
    operationName: string;
}

export function resolveNodeOperationType({
    componentName,
    componentVersion,
    currentType,
    operationName,
}: ResolveNodeOperationTypeProps): string | undefined {
    if (componentVersion === undefined) {
        return currentType;
    }

    return `${componentName}/v${componentVersion}/${operationName}`;
}
