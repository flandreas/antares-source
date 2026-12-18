/** The Antares mark: a bright star with a soft halo. */
export function AntaresMark({ size = 20 }: { size?: number }) {
	return (
		<svg width={size} height={size} viewBox="0 0 24 24" aria-hidden="true" className="mark">
			<circle cx="12" cy="12" r="10" fill="var(--accent)" opacity="0.16" />
			<path d="M12 3.5 13.9 10.1 20.5 12 13.9 13.9 12 20.5 10.1 13.9 3.5 12 10.1 10.1Z" fill="var(--accent)" />
		</svg>
	)
}
