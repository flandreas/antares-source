// User-facing FSM operations with their dialogs.
import { engine } from '../../../core/engine'
import { askNewItemName } from '../../projectActions'
import { fsmApi } from './api'
import { t } from '../../../i18n/en/fsm'

/** Asks for a name and creates a new state machine (desktop: NewFSMAction). */
export async function newStateMachine(): Promise<void> {
	const name = await askNewItemName(t('newStateMachineTitle'), 'fsm', t('defaultName'), t('createStateMachine'))
	if (name) fsmApi.create(name)
}

/** Synthesizes a circuit implementing the open state machine, without saving its truth table first. */
export async function createCircuit(): Promise<void> {
	engine.save()
	const error = await fsmApi.kotlin.truthTableError()
	if (error) {
		engine.message('warning', t('cantCreateCircuit'), error)
		return
	}
	const { createCircuit } = await import('../truthtable/dialogs')
	await createCircuit('fsm', engine.state.document?.name ?? t('defaultName'), true)
}

/**
 * Creates a truth table implementing the open state machine and opens it
 * (desktop: FSMPanelController.createTruthTable). Validation errors are shown instead.
 */
export async function createTruthTable(): Promise<void> {
	engine.save()
	const error = await fsmApi.kotlin.truthTableError()
	if (error) {
		engine.message('warning', t('cantCreateTruthTable'), error)
		return
	}
	const fsmName = engine.state.document?.name ?? t('defaultName')
	const name = await askNewItemName(t('createTruthTable'), 'truthTable', fsmName, t('createTruthTable'))
	if (!name) return
	await fsmApi.kotlin.createTruthTable(name)
}
