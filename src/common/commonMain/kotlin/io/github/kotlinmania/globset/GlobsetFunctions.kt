package io.github.kotlinmania.globset

import io.github.kotlinmania.regexautomata.MatchKind
import io.github.kotlinmania.regexautomata.meta.Regex
import io.github.kotlinmania.regexautomata.util.syntax.Config
import io.github.kotlinmania.rustlang.alloc.alloc.Global
import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
import io.github.kotlinmania.rustlang.alloc.vec.Vec
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.str.rustChars

internal fun newRegex(pat: String): Result<Regex, Error> {
    val syntax = Config.new().utf8(false).dotMatchesNewLine(true)
    val config = Regex.config().utf8Empty(false).nfaSizeLimit(10 * (1 shl 20)).hybridCacheCapacity(10 * (1 shl 20))
    return Regex.builder().syntax(syntax).configure(config).build(pat).mapErr({ err -> Error(glob = RustAllocString.from(pat), kind = ErrorKind.Regex(err.toString())) })
}

internal fun newRegexSet(pats: Vec<RustAllocString, Global>): Result<Regex, Error> {
    val syntax = Config.new().utf8(false).dotMatchesNewLine(true)
    val config = Regex.config().matchKind(MatchKind.All).utf8Empty(false).nfaSizeLimit(10 * (1 shl 20)).hybridCacheCapacity(10 * (1 shl 20))
    return Regex.builder().syntax(syntax).configure(config).buildMany(pats).mapErr({ err -> Error(glob = null, kind = ErrorKind.Regex(err.toString())) })
}

/**
 * Escape meta-characters within the given glob pattern.
 *
 * The escaping works by surrounding meta-characters with brackets. For
 * example, `*` becomes `[*]`.
 *
 * # Example
 *
 * ```kotlin
 * check(escape("foo*bar") == "foo[*]bar")
 * check(escape("foo?bar") == "foo[?]bar")
 * check(escape("foo[bar") == "foo[[]bar")
 * check(escape("foo]bar") == "foo[]]bar")
 * check(escape("foo{bar") == "foo[{]bar")
 * check(escape("foo}bar") == "foo[}]bar")
 * ```
 */
public fun escape(s: String): RustAllocString {
    val escaped = RustAllocString.withCapacity(s.length)
    for (c in s.rustChars()) {
        when (c) {
            // note that ! does not need escaping because it is only special
            // inside brackets
            '?', '*', '[', ']', '{', '}' -> {
                escaped.push('[')
                escaped.push(c)
                escaped.push(']')
            }
            else -> {
                val c1 = c
                escaped.push(c1)
            }
        }
    }
    return escaped
}
