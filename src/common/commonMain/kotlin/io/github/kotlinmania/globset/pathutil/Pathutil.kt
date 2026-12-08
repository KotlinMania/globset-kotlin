// port-lint: source pathutil.rs
package io.github.kotlinmania.globset.pathutil

import io.github.kotlinmania.bstr.ByteSlice
import io.github.kotlinmania.bstr.ByteVec
import io.github.kotlinmania.rustlang.core.clone.clone
import io.github.kotlinmania.rustlang.core.mem.get

/**
 * The final component of the path, if it is a normal file.
 *
 * If the path terminates in `..`, or consists solely of a root of prefix,
 * fileName will return `None`.
 */
public fun fileName(path: List<UByte>): List<UByte>? {
    if (path.isEmpty()) {
        return null
    }
    val lastSlash = path.rfindByte(47u.toUByte()).map({ i -> i + 1 }).unwrapOr(0)
    val got =
        when (path) {
            is Cow.Borrowed -> {
                val (path1) = path
                path1[lastSlash until path1.size]
            }
            is Cow.Owned -> {
                val (path2) = path
                var path3 = path2.clone()
                path3.drainBytes(0 until lastSlash)
                path3
            }
        }
    if (got.contentEquals("..".encodeToByteArray())) {
        return null
    }
    return got
}

/**
 * Return a file extension given a path's file name.
 *
 * Note that this does NOT match the semantics of std.path.Path.extension.
 * Namely, the extension includes the `.` and matching is otherwise more
 * liberal. Specifically, the extension is:
 *
 * * None, if the file name given is empty;
 * * None, if there is no embedded `.`;
 * * Otherwise, the portion of the file name starting with the final `.`.
 *
 * e.g., A file name of `.rs` has an extension `.rs`.
 *
 * N.B. This is done to make certain glob match optimizations easier. Namely,
 * a pattern like `*.rs` is obviously trying to match files with a `rs`
 * extension, but it also matches files like `.rs`, which doesn't have an
 * extension according to std.path.Path.extension.
 */
public fun fileNameExt(name: List<UByte>): List<UByte>? {
    if (name.isEmpty()) {
        return null
    }
    val lastDotAt =
        when (val matchVal = name.rfindByte(46u.toUByte())) {
            null -> { return null }
            else -> {
                val i = matchVal
                i
            }
        }
    return when (name) {
        is Cow.Borrowed -> {
            val (name1) = name
            name1[lastDotAt until name1.size]
        }
        is Cow.Owned -> {
            val (name2) = name
            var name3 = name2.clone()
            name3.drainBytes(0 until lastDotAt)
            name3
        }
    }
}

/**
 * Normalizes a path to use `/` as a separator everywhere, even on platforms
 * that recognize other characters as separators.
 */
public fun normalizePath(path: List<UByte>): List<UByte> {
    for (i in 0 until path.size) {
        if (path[i] == 47u.toUByte() || !isSeparator(path[i].toInt().toChar())) {
            continue
        }
        path.toMut()[i] = 47u.toUByte()
    }
    return path
}
