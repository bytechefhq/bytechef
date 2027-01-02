import {Component, type ReactNode} from 'react';

interface ChatBoundaryState {
    hasFailed: boolean;
}

export class ChatBoundary extends Component<{children: ReactNode}, ChatBoundaryState> {
    state: ChatBoundaryState = {hasFailed: false};

    static getDerivedStateFromError(): ChatBoundaryState {
        return {hasFailed: true};
    }

    render() {
        return this.state.hasFailed ? (
            <p className="p-4 text-sm text-destructive" role="alert">
                The chat could not be shown. Reload the page.
            </p>
        ) : (
            this.props.children
        );
    }
}
