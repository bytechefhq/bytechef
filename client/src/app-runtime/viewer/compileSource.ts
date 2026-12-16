import {Parser} from 'acorn';
import jsx from 'acorn-jsx';
import {transform} from 'sucrase';

export interface CompiledI {
    code: string;
}

export interface CompileErrorI {
    column?: number;
    error: string;
    line?: number;
}

export type CompileResultType = CompiledI | CompileErrorI;

const FILE_PATH = 'App.tsx';

const STACK_ERROR_NAMES = ['InternalError', 'RangeError'];

const JsxParser = Parser.extend(jsx());

export function compileSource(source: string): CompileResultType {
    try {
        const {code: untypedCode} = transform(source, {
            filePath: FILE_PATH,
            jsxRuntime: 'preserve',
            transforms: ['typescript', 'jsx'],
        });

        const syntaxError = findSyntaxError(untypedCode);

        if (syntaxError) {
            return syntaxError;
        }

        const {code} = transform(source, {
            filePath: FILE_PATH,
            jsxRuntime: 'classic',
            production: true,
            transforms: ['typescript', 'jsx', 'imports'],
        });

        return {code};
    } catch (error) {
        return toCompileError(error, 0);
    }
}

function findSyntaxError(code: string) {
    try {
        JsxParser.parse(code, {ecmaVersion: 'latest', locations: true, sourceType: 'module'});
    } catch (error) {
        return toCompileError(error, 1);
    }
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
