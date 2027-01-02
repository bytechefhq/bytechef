import {Component, type ReactNode} from 'react';

interface ChatErrorBoundaryProps {
    children: ReactNode;
}

export class ChatErrorBoundary extends Component<ChatErrorBoundaryProps, {hasError: boolean}> {
    state = {hasError: false};

    static getDerivedStateFromError() {
        return {hasError: true};
    }

    render() {
        if (this.state.hasError) {
            return (
                <p className="p-4 text-sm" role="alert">
                    The chat could not be shown. Reload the page to try again.
                </p>
            );
        }

        return this.props.children;
    }
}
