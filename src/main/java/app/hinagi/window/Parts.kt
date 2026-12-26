/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.window

import kotlin.reflect.KProperty
import mozilla.components.support.base.log.logger.Logger

/**
 * What a group of components is made of, by the name of the property.
 *
 * A window has components of its own, but they are the same ones as everywhere else, apart from the few in [own] that
 * the window sees in its own way.
 */
class Parts(private val shared: Parts? = null, private val own: Map<String, Any> = emptyMap()) {
    private val made = HashMap<String, Lazy<*>>()

    fun <T> lazy(create: () -> T) = Part(this, create)

    /** For a part that is not behind a delegated property. */
    @Synchronized
    fun <T> lazy(name: String, create: () -> T): Lazy<T> {
        @Suppress("UNCHECKED_CAST")
        return when {
            name in own -> lazyOf(own.getValue(name) as T)
            shared != null -> shared.lazy(name, create)
            else -> made.getOrPut(name) { kotlin.lazy(create) } as Lazy<T>
        }
    }

    /** A part whose name is not known until it is given to a property. */
    class Part<T>(private val parts: Parts, private val create: () -> T) : Lazy<T> {
        private val alone = kotlin.lazy {
            // Two of a kind may well get in each other's way, databases above all.
            if (parts.shared != null) Logger("Parts").error("A window has made a part of its own", Throwable())
            create()
        }

        override val value: T
            get() = alone.value

        override fun isInitialized() = alone.isInitialized()

        operator fun provideDelegate(owner: Any?, property: KProperty<*>): Lazy<T> = parts.lazy(property.name, create)
    }
}
