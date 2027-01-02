export interface AppUserI {
    id: number | string;
    login: string;
    name: string;
}

export function createWorkerSource(
    runtimeSource: string,
    user: AppUserI,
    compiledApp: string,
    hasIcon: boolean,
    withLines = false
): string {
    const opening = `${runtimeSource}\n;__start(${JSON.stringify(user)},function(require,exports,React){`;

    const firstAppLine = opening.split('\n').length;

    return `${opening}${compiledApp}\n},${firstAppLine},${hasIcon}${withLines ? ',true' : ''});\n`;
}
