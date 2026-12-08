// port-lint: tests pathutil.rs
package io.github.kotlinmania.globset.pathutil

import io.github.kotlinmania.bstr.B
import io.github.kotlinmania.bstr.ByteVec
import io.github.kotlinmania.rustlang.alloc.vec.fromVecUByte

public class PathutilInlineTests {
    @kotlin.test.Test
    public fun ext1() {
        val bs = fromVecUByte("foo.rs")
        val got = fileNameExt(bs)
        check(".rs"?.let({ s -> B(s) }) == got)
    }

    @kotlin.test.Test
    public fun ext2() {
        val bs = fromVecUByte(".rs")
        val got = fileNameExt(bs)
        check(".rs"?.let({ s -> B(s) }) == got)
    }

    @kotlin.test.Test
    public fun ext3() {
        val bs = fromVecUByte("..rs")
        val got = fileNameExt(bs)
        check(".rs"?.let({ s -> B(s) }) == got)
    }

    @kotlin.test.Test
    public fun ext4() {
        val bs = fromVecUByte("")
        val got = fileNameExt(bs)
        check(null?.let({ s -> B(s) }) == got)
    }

    @kotlin.test.Test
    public fun ext5() {
        val bs = fromVecUByte("foo")
        val got = fileNameExt(bs)
        check(null?.let({ s -> B(s) }) == got)
    }

    @kotlin.test.Test
    public fun normal1() {
        val bs = Vec.fromSlice("foo".encodeToByteArray().map { it.toUByte() })
        val got = normalizePath(bs)
        check("foo".encodeToByteArray().toVec() == got.intoOwned())
    }

    @kotlin.test.Test
    public fun normal2() {
        val bs = Vec.fromSlice("foo/bar".encodeToByteArray().map { it.toUByte() })
        val got = normalizePath(bs)
        check("foo/bar".encodeToByteArray().toVec() == got.intoOwned())
    }
}
