import Button from '@/components/Button/Button';
import {captureRenderError} from '@/shared/error/captureRenderError';
import {AlertCircle} from 'lucide-react';
import {Component, ErrorInfo, ReactNode} from 'react';

interface Props {
    children: ReactNode;
    fallback?: ReactNode;
    onReset?: () => void;
    resetKey?: string;
}

interface StateI {
    hasError: boolean;
    error?: Error;
}

class ErrorBoundary extends Component<Props, StateI> {
    constructor(props: Props) {
        super(props);

        this.state = {hasError: false};
    }

    static getDerivedStateFromError(error: Error): StateI {
        return {error, hasError: true};
    }

    componentDidCatch(error: Error, errorInfo: ErrorInfo): void {
        console.error('ErrorBoundary caught an error:', error, errorInfo);

        void captureRenderError(error, {componentStack: errorInfo.componentStack, source: 'error_boundary'});
    }

    componentDidUpdate(previousProps: Props, previousState: StateI): void {
        if (this.state.hasError && previousState.hasError && previousProps.resetKey !== this.props.resetKey) {
            this.handleReset();
        }
    }

    handleReset = (): void => {
        this.setState({error: undefined, hasError: false});
        this.props.onReset?.();
    };

    render(): ReactNode {
        if (this.state.hasError) {
            if (this.props.fallback) {
                return this.props.fallback;
            }

            return (
                <div className="flex size-full flex-col items-center justify-center p-8">
                    <div className="max-w-md space-y-4 text-center">
                        <AlertCircle className="mx-auto size-12 text-destructive" />

                        <h2 className="text-lg font-semibold">Something went wrong</h2>

                        <p className="text-sm text-muted-foreground">
                            {this.state.error?.message || 'An unexpected error occurred while rendering this component'}
                        </p>

                        <Button label="Try again" onClick={this.handleReset} variant="outline" />
                    </div>
                </div>
            );
        }

        return this.props.children;
    }
}

export default ErrorBoundary;
