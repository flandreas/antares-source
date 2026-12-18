import type { ConnectMethod } from '../core/engine'
import { formatShortcut, isTouch } from './hooks'
import { t } from '../i18n/en/preferences'

/**
 * How to wire with [method], for hints. Wires are branched by ending a new wire on them, or by starting one on
 * the wire with Alt held (without Alt, dragging a wire moves its segment).
 */
export function wiringHints(method: ConnectMethod) {
	const alt = formatShortcut('Alt')
	return method === 'setPoints'
		? {
				connect: t('setPointsConnect'),
				branch: isTouch ? t('setPointsBranchTouch') : t('setPointsBranch', alt),
				status: t('setPointsStatus'),
				connectKeys: t('setPointsConnectKeys'),
				branchKeys: t('setPointsBranchKeys', alt),
			}
		: {
				connect: t('autoLayoutConnect'),
				branch: isTouch ? t('autoLayoutBranchTouch') : t('autoLayoutBranch', alt),
				status: t('autoLayoutStatus'),
				connectKeys: t('autoLayoutConnectKeys'),
				branchKeys: t('autoLayoutBranchKeys', alt),
			}
}
