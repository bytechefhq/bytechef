const GRAALVM_LANGUAGES = new Set(['javascript', 'python']);

export const isGraalVmLanguage = (language: string): boolean => GRAALVM_LANGUAGES.has(language.toLowerCase());
