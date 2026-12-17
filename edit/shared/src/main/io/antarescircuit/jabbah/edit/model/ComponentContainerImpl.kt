package io.antarescircuit.jabbah.edit.model

import io.antarescircuit.jabbah.draw.DrawableContainer
import io.antarescircuit.jabbah.draw.container.DrawableContainerImpl
import io.antarescircuit.jabbah.edit.Component
import io.antarescircuit.jabbah.edit.ComponentContainer
import io.antarescircuit.jabbah.edit.StackingOrderPosition
import io.antarescircuit.jabbah.io.*

/**
 * A standard implementation of a [ComponentContainer].
 */
open class ComponentContainerImpl<T: Component> : DrawableContainerImpl<T>(), ComponentContainer<T> {

    /** Determines whether this [Storable] is currently resolving child objects from persistent store */
    protected var resolvingFromStore: Boolean = false

    override fun add(drawable: T, index: Int): DrawableContainer<T> {
        if (!contains(drawable)) {
            if (!resolvingFromStore) {
                drawable.id = getMaxId() + 1
            }
            return super.add(drawable, index)
        }
        return this
    }

    /** ---- [ComponentContainer] interface */

    override fun getWithId(id: Int): T? = drawables.firstOrNull { it.id == id }

	override fun getWidthIds(ids: Collection<Int>): Collection<T> =
		drawables.filter { ids.contains(it.id) }

	override fun getStackingOrderPosition(componentId: Int): Int {
		val component = getWithId(componentId)
		val position = children.indexOf(component)
		if (position < 0) {
			throw NoSuchElementException("component not contained")
		}
		return position
	}

	override fun setStackingOrderPosition(position: Int, componentId: Int) {
		val component = getWithId(componentId)!!
		val currentPosition = children.indexOf(component)
		if (currentPosition < 0) {
			throw NoSuchElementException("component not contained")
		}
		if (position < 0 || position >= drawables.size) {
			throw IndexOutOfBoundsException("position $position out of bounds")
		}
		if (position == currentPosition) {
			return
		}

		children.remove(component)
		children.add(position, component)
		invalidateDrawingOrder()

		component.invalidate()
	}

	override fun getStackingOrderPositions(componentIds: Collection<Int>): List<StackingOrderPosition> {
		val positions = mutableListOf<StackingOrderPosition>()
		componentIds.forEach { componentId -> positions.add(StackingOrderPosition(getStackingOrderPosition(componentId), componentId)) }
		positions.sort()
		return positions
	}

    /** ---- [Storable] interface */

    override var isReading: Boolean = false
    override var cachedIdentityHash: Int = 0

    override fun write(writer: StoreWriter) {
        writer.writeStorables("components", backToFrontIterator())
    }

    override fun read(reader: StoreReader) {
        clear()
        for (storable in reader.readStorables<Component>("components")) {
            reader.requestResolution(this, Reference(
                name = "component",
                additionalInfo = storable,
                resolveAfter = listOf(reader.getGlobalId(storable))
            ))
        }
    }

	override fun resolve(reference: Reference, referenceResolver: ReferenceResolver) {
		if (reference.name == "component") {
			try {
				resolvingFromStore = true
				@Suppress("UNCHECKED_CAST")
				add(reference.additionalInfo as T)
			} finally {
				resolvingFromStore = false
			}
		}
	}

	override fun allResolutionDone() {
		super.allResolutionDone()
		fixMissingComponentIds()
		updateBoundingBox()
	}

	/**
	 * Due to bug #401 (Auto-generating symbols incompatible with already created symbols),
	 * some [Component]s didn't store an ID, leading to possibly multiple [Component]s with ID 0.
	 */
	private fun fixMissingComponentIds() {
		drawables.filter { it.id == 0 }.forEach { it.id = getMaxId() + 1 }
	}

    /** ---- [ComponentContainerImpl] */

    /** Returns the maximum of the identifications of all contained [Component]s.*/
    private fun getMaxId(): Int {
        if (drawables.isEmpty()) {
            return 0
        }
        return drawables.maxByOrNull { it.id }!!.id
    }
}
