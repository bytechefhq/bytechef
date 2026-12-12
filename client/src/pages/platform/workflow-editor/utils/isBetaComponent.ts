const BETA_COMPONENT_NAMES = ['dataStream'];

export default function isBetaComponent(componentName: string | undefined) {
    return !!componentName && BETA_COMPONENT_NAMES.includes(componentName);
}
