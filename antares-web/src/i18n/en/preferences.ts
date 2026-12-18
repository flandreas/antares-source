import { translator, type Catalog } from '..'

export const en = {
	title: 'Preferences',
	done: 'Done',
	apply: 'Apply and restart',
	restartNote: 'The editor restarts to apply the language and circuit display. Your work is saved; undo starts over.',

	general: 'Language and appearance',
	language: 'Language',
	systemDefault: (language: string) => `System default (${language})`,
	appearance: 'Appearance',
	system: 'System',
	light: 'Light',
	dark: 'Dark',
	systemHint: (dark: boolean) => `Follow your system appearance (currently ${dark ? 'dark' : 'light'}).`,

	wires: 'Drawing wires',
	dragPins: 'Drag from pin to pin',
	dragPinsHint: 'Wires are routed automatically.',
	dragPinsAlt: (alt: string) => ` Hold ${alt} to place waypoints instead.`,
	clickPins: 'Click pins and waypoints',
	clickPinsHint: 'Click a pin, click to add corners, click the target pin.',
	clickPinsAlt: (alt: string) => ` Hold ${alt} to drag instead.`,

	display: 'Circuit display',
	displayUnavailable: 'The circuit display preferences could not be loaded.',

	// Wiring hints (see wiringHints)
	setPointsConnect: 'Click a pin, click to add corners, then click the target pin.',
	setPointsBranchTouch: 'To branch a wire, end a new wire on it.',
	setPointsBranch: (alt: string) => `To branch a wire, end a new wire on it, or ${alt}-click the wire to start one there.`,
	setPointsStatus: 'click a pin, then another pin to wire',
	setPointsConnectKeys: 'Click a pin, then another pin',
	setPointsBranchKeys: (alt: string) => `${alt}-click a wire`,
	autoLayoutConnect: 'Drag from a pin to another pin to connect them.',
	autoLayoutBranchTouch: 'To branch a wire, drag from a pin it connects to.',
	autoLayoutBranch: (alt: string) => `To branch a wire, drag from a pin it connects to, or hold ${alt} and drag from the wire.`,
	autoLayoutStatus: 'drag from pin to pin to wire',
	autoLayoutConnectKeys: 'Drag from pin to pin',
	autoLayoutBranchKeys: (alt: string) => `${alt} + drag from a wire`,
} satisfies Catalog

export const t = translator('preferences', en)
