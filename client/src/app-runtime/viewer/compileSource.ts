import {Parser, type Program, type Token, tokTypes} from 'acorn';
import jsx from 'acorn-jsx';
import {transform} from 'sucrase';

import {type SourceElementI, readElements} from './sourceElements';

export interface CompiledI {
    code: string;
    elements?: SourceElementI[];
}

export interface CompileErrorI {
    column?: number;
    error: string;
    line?: number;
}

export interface CompileRequestI {
    source: string;
    withLines: boolean;
}

export type CompileResultType = CompiledI | CompileErrorI;

// eslint-disable-next-line @typescript-eslint/no-explicit-any
type AnyParserType = any;

const FILE_PATH = 'App.tsx';

const HTML_COMMENT_PATTERN = /<!--|-->/;

const STACK_ERROR_NAMES = ['InternalError', 'RangeError'];

const ScriptParser = Parser.extend(refuseModuleSyntax, jsx());

export function compileSource({source, withLines}: CompileRequestI): CompileResultType {
    try {
        const {code: untypedCode} = transform(source, {
            filePath: FILE_PATH,
            jsxRuntime: 'preserve',
            transforms: ['typescript', 'jsx'],
        });

        const parsed = parseSource(untypedCode);

        if ('error' in parsed) {
            return parsed;
        }

        const {code} = transform(source, {
            filePath: FILE_PATH,
            jsxRuntime: 'classic',
            production: !withLines,
            transforms: ['typescript', 'jsx', 'imports'],
        });

        return {
            code: separateHtmlComments(code),
            ...(withLines && {elements: readElements(parsed.program, untypedCode)}),
        };
    } catch (error) {
        return toCompileError(error, 0);
    }
}

function parseSource(code: string): CompileErrorI | {program: Program} {
    try {
        return {program: ScriptParser.parse(code, {ecmaVersion: 'latest', locations: true, sourceType: 'module'})};
    } catch (error) {
        return toCompileError(error, 1);
    }
}

function refuseModuleSyntax(BaseParser: AnyParserType): AnyParserType {
    return class extends BaseParser {
        get canAwait() {
            return super.canAwait && this.inAsync;
        }

        parseImportMeta(node: {start: number}) {
            this.raise(node.start, "An app cannot use 'import.meta'");
        }
    };
}

function separateHtmlComments(code: string) {
    if (!HTML_COMMENT_PATTERN.test(code)) {
        return code;
    }

    const tokens: Token[] = [];

    Parser.parse(code, {ecmaVersion: 'latest', locations: true, onToken: tokens, sourceType: 'module'});

    let safeCode = '';
    let copiedEnd = 0;

    for (const {end, start, type} of tokens) {
        if (
            (type === tokTypes.relational && code.startsWith('<!--', start)) ||
            (type === tokTypes.incDec && code.startsWith('-->', start))
        ) {
            safeCode += `${code.slice(copiedEnd, end)} `;

            copiedEnd = end;
        }
    }

    return safeCode + code.slice(copiedEnd);
}

function toCompileError(error: unknown, columnOffset: number): CompileErrorI {
    const {loc, message, name} = (error ?? {}) as {
        loc?: {column?: unknown; line?: unknown};
        message?: unknown;
        name?: unknown;
    };

    if (typeof name === 'string' && STACK_ERROR_NAMES.includes(name)) {
        return {error: 'The source has too many parts inside one another to be compiled.'};
    }

    const compileError: CompileErrorI = {error: 'The source could not be compiled.'};

    if (typeof message === 'string') {
        compileError.error = message.replace(/^Error transforming App\.tsx: /, '').replace(/ \(\d+:\d+\)$/, '');
    }

    if (Number.isSafeInteger(loc?.line) && Number.isSafeInteger(loc?.column)) {
        compileError.column = (loc!.column as number) + columnOffset;
        compileError.line = loc!.line as number;
    }

    return compileError;
}
