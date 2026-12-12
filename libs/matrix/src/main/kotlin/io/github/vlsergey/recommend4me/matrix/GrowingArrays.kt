package io.github.vlsergey.recommend4me.matrix

/**
 * ARRAYS OF NUMBERS THAT GROW AS THEY ARE FILLED, none boxed: of the rows of an index, the pairs of a model or the
 * answers of a source — millions — a list of boxed numbers was an object a number, the most of what a reading made for
 * the collector. Each doubles its room as it fills, and gives what it holds as a plain array ([toArray]).
 */
class GrowingInts {
    private var items = IntArray(START)
    var size = 0
        private set

    operator fun plusAssign(x: Int) {
        if (size == items.size) items = items.copyOf(size * 2)
        items[size++] = x
    }

    operator fun get(i: Int): Int = items[i]

    /** Nothing held: the room kept for what comes next. */
    fun clear() {
        size = 0
    }

    fun toArray(): IntArray = items.copyOf(size)
}

/** Longs that grow as they are filled, none boxed ([GrowingInts]). */
class GrowingLongs {
    private var items = LongArray(START)
    private var size = 0

    operator fun plusAssign(x: Long) {
        if (size == items.size) items = items.copyOf(size * 2)
        items[size++] = x
    }

    fun toArray(): LongArray = items.copyOf(size)
}

/** Floats that grow as they are filled, none boxed ([GrowingInts]). */
class GrowingFloats {
    private var items = FloatArray(START)
    var size = 0
        private set

    operator fun plusAssign(x: Float) {
        if (size == items.size) items = items.copyOf(size * 2)
        items[size++] = x
    }

    operator fun get(i: Int): Float = items[i]

    fun toArray(): FloatArray = items.copyOf(size)
}

/** Doubles that grow as they are filled, none boxed ([GrowingInts]). */
class GrowingDoubles {
    private var items = DoubleArray(START)
    private var size = 0

    operator fun plusAssign(x: Double) {
        if (size == items.size) items = items.copyOf(size * 2)
        items[size++] = x
    }

    fun toArray(): DoubleArray = items.copyOf(size)
}

/** The room a growing array starts with. */
private const val START = 16
