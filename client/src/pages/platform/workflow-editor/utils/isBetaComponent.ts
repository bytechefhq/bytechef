const BETA_COMPONENT_NAMES = new Set(['dataStream']);

export default function isBetaComponent(componentName: string | undefined) {
    return !!componentName && BETA_COMPONENT_NAMES.has(componentName);
}
