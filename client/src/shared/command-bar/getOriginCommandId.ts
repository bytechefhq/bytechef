const RESOURCE_RESULT_ID_PATTERN = /^resource\.(?!open\.)([^.]+)\./;

export function getOriginCommandId(commandId: string): string {
    const resourceResultMatch = RESOURCE_RESULT_ID_PATTERN.exec(commandId);

    return resourceResultMatch ? `resource.open.${resourceResultMatch[1]}` : commandId;
}
