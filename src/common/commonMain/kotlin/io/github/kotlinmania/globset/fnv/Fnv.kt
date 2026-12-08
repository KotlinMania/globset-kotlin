// port-lint: source fnv.rs
package io.github.kotlinmania.globset.fnv

import io.github.kotlinmania.rustlang.core.hash.BuildHasherDefault
import io.github.kotlinmania.rustlang.core.num.wrappingMul

/**
 * A convenience alias for creating a hash map with an FNV hasher.
 */
public typealias HashMap<K, V> = HashMap<K, V, BuildHasherDefault<Hasher>>

/**
 * A hasher that implements the Fowler–Noll–Vo (FNV) hash.
 */
public open class Hasher(
    public var value: ULong,
) {
    public var field0: ULong
        get() = value
        set(v) {
            value = v
        }

    public open fun finish(): ULong = this.value

    public open fun write(bytes: List<UByte>) {
        for (byte in bytes) {
            this.value = this.value xor byte.toULong()
            this.value = this.value.wrappingMul(Hasher.PRIME)
        }
    }

    public companion object {
        public val OFFSET_BASIS: ULong = 0xcbf29ce484222325uL

        public val PRIME: ULong = 0x100000001b3uL

        public fun default(): Hasher = Hasher(Hasher.OFFSET_BASIS)
    }
}
