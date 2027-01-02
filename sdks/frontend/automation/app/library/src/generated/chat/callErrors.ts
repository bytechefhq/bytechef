export class CallError extends Error {
    constructor(
        message: string,
        readonly code?: string
    ) {
        super(message);
    }
}

export class SessionEndedError extends Error {}

export class UnreachableError extends Error {}
