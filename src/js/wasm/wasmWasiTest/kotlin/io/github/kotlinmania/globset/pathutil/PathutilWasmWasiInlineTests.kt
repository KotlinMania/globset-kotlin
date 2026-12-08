// port-lint: tests pathutil.rs
package io.github.kotlinmania.globset.pathutil

import io.github.kotlinmania.bstr.B
import io.github.kotlinmania.bstr.ByteVec

public class PathutilWasmWasiInlineTests {
    @kotlin.test.Test
    public fun normal3() {
        val bs = Vec.fromSlice("foo\\bar".encodeToByteArray().map { it.toUByte() })
        val got = normalizePath(bs)
        check("foo/bar".encodeToByteArray().toVec() == got.intoOwned())
    }

    @kotlin.test.Test
    public fun normal4() {
        val bs = Vec.fromSlice("foo\\bar/baz".encodeToByteArray().map { it.toUByte() })
        val got = normalizePath(bs)
        check("foo/bar/baz".encodeToByteArray().toVec() == got.intoOwned())
    }
}
