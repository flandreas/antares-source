import { Component, type ErrorInfo, type ReactNode } from 'react'
import { t } from '../i18n/en/common'

interface Props {
	/** What failed, for the message, e.g. "This panel". */
	label?: string
	/** Replaces the default inline message, e.g. to keep a dialog closable. */
	fallback?: (error: Error, retry: () => void) => ReactNode
	children: ReactNode
}

/**
 * Contains render errors of feature-provided UI, so a failing panel shows a compact message instead of blanking
 * the whole app. Give it a `key` (e.g. the document UUID) to start over when the content changes.
 */
export class ErrorBoundary extends Component<Props, { error: Error | null }> {
	state = { error: null as Error | null }

	static getDerivedStateFromError(error: Error) {
		return { error }
	}

	componentDidCatch(error: Error, info: ErrorInfo) {
		console.error(`${this.props.label ?? 'A view'} failed`, error, info.componentStack)
	}

	private retry = () => this.setState({ error: null })

	render() {
		const { error } = this.state
		if (!error) return this.props.children
		if (this.props.fallback) return this.props.fallback(error, this.retry)
		return (
			<div className="empty-small" role="alert" style={{ color: 'var(--danger)' }}>
				{t('notShown', this.props.label ?? t('thisView'))}{' '}
				<button type="button" className="link-btn" onClick={this.retry}>
					{t('tryAgain')}
				</button>
			</div>
		)
	}
}
