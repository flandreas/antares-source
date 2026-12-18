import type { ReactNode } from 'react'

/** What an empty panel shows: an icon, a short title, and a sentence on what belongs here. */
export function EmptyState({ icon, title, children }: { icon: ReactNode; title: string; children?: ReactNode }) {
	return (
		<div className="empty-state">
			<span className="empty-state-icon" aria-hidden="true">
				{icon}
			</span>
			<strong>{title}</strong>
			{children && <p>{children}</p>}
		</div>
	)
}
