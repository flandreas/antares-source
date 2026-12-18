/** Opens the command search (see CommandPalette.tsx), whose code is loaded when it is first used. */
export function showCommandPalette() {
	void import('./CommandPalette').then((m) => m.openCommandPalette())
}
