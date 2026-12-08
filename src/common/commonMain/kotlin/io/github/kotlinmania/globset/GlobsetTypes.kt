package io.github.kotlinmania.globset

import io.github.kotlinmania.regexautomata.PatternSet
import io.github.kotlinmania.regexautomata.meta.Regex
import io.github.kotlinmania.rustlang.alloc.alloc.Global
import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
import io.github.kotlinmania.rustlang.alloc.vec.Vec
import io.github.kotlinmania.rustlang.core.result.Result

/**
 * The kind of error that can occur when parsing a glob pattern.
 */
public sealed class ErrorKind {
    /**
     * **DEPRECATED**.
     *
     * This error used to occur for consistency with git's glob specification,
     * but the specification now accepts all uses of `* *`. When `* *` does not
     * appear adjacent to a path separator or at the beginning/end of a glob,
     * it is now treated as two consecutive `*` patterns. As such, this error
     * is no longer used.
     */
    public data object InvalidRecursive : ErrorKind()
    /**
     * Occurs when a character class (e.g., `[abc]`) is not closed.
     */
    public data object UnclosedClass : ErrorKind()
    /**
     * Occurs when a range in a character (e.g., `[a - z]`) is invalid. For
     * example, if the range starts with a lexicographically larger character
     * than it ends with.
     */
    public data class InvalidRange(public var field0: Char, public var field1: Char) : ErrorKind()
    /**
     * Occurs when a `)` is found without a matching `(`.
     */
    public data object UnopenedAlternates : ErrorKind()
    /**
     * Occurs when a `(` is found without a matching `)`.
     */
    public data object UnclosedAlternates : ErrorKind()
    /**
     * **DEPRECATED**.
     *
     * This error used to occur when an alternating group was nested inside
     * another alternating group, e.g., `( ( a, b ), ( c, d ) )`. However, this is now
     * supported and as such this error cannot occur.
     */
    public data object NestedAlternates : ErrorKind()
    /**
     * Occurs when an unescaped '\' is found at the end of a glob.
     */
    public data object DanglingEscape : ErrorKind()
    /**
     * An error associated with parsing or compiling a regex.
     */
    public data class Regex(public var value: RustAllocString) : ErrorKind()

    public fun rustEquals(other: ErrorKind): Boolean = this == other

    public open fun description(): String =
        when (this) {
            ErrorKind.InvalidRecursive -> {
                "invalid use of **; must be one path component"
            }
            ErrorKind.UnclosedClass -> {
                "unclosed character class; missing ']'"
            }
            is ErrorKind.InvalidRange -> "invalid character range"
            ErrorKind.UnopenedAlternates -> {
                "unopened alternate group; missing '{' (maybe escape '}' with '[}]'?)"
            }
            ErrorKind.UnclosedAlternates -> {
                "unclosed alternate group; missing '}' (maybe escape '{' with '[{]'?)"
            }
            ErrorKind.NestedAlternates -> {
                "nested alternate groups are not allowed"
            }
            ErrorKind.DanglingEscape -> "dangling '\\'"
            is ErrorKind.Regex -> {
                val (err) = this
                err
            }
        }

    public open fun fmt(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> =
        when (this) {
            ErrorKind.InvalidRecursive -> run { f.append("${this.description()}"); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
            ErrorKind.UnclosedClass -> run { f.append("${this.description()}"); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
            ErrorKind.UnopenedAlternates -> run { f.append("${this.description()}"); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
            ErrorKind.UnclosedAlternates -> run { f.append("${this.description()}"); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
            ErrorKind.NestedAlternates -> run { f.append("${this.description()}"); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
            ErrorKind.DanglingEscape -> run { f.append("${this.description()}"); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
            is ErrorKind.Regex -> run { f.append("${this.description()}"); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
            is ErrorKind.InvalidRange -> {
                val (s, e) = this
                run { f.append("invalid range; '$s' > '$e'"); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
            }
        }
}

public sealed class GlobSetMatchStrategy {
    public data class Literal(public var value: LiteralStrategy) : GlobSetMatchStrategy()
    public data class BasenameLiteral(public var value: BasenameLiteralStrategy) : GlobSetMatchStrategy()
    public data class Extension(public var value: ExtensionStrategy) : GlobSetMatchStrategy()
    public data class Prefix(public var value: PrefixStrategy) : GlobSetMatchStrategy()
    public data class Suffix(public var value: SuffixStrategy) : GlobSetMatchStrategy()
    public data class RequiredExtension(public var value: RequiredExtensionStrategy) : GlobSetMatchStrategy()
    public data class Regex(public var value: RegexSetStrategy) : GlobSetMatchStrategy()

    public open fun isMatch(candidate: Candidate): Boolean =
        when (this) {
            is io.github.kotlinmania.regexsyntax.ast.Literal -> {
                val (s) = this
                s.isMatch(candidate)
            }
            is GlobSetMatchStrategy.BasenameLiteral -> {
                val (s1) = this
                s1.isMatch(candidate)
            }
            is GlobSetMatchStrategy.Extension -> {
                val (s2) = this
                s2.isMatch(candidate)
            }
            is GlobSetMatchStrategy.Prefix -> {
                val (s3) = this
                s3.isMatch(candidate)
            }
            is GlobSetMatchStrategy.Suffix -> {
                val (s4) = this
                s4.isMatch(candidate)
            }
            is GlobSetMatchStrategy.RequiredExtension -> {
                val (s5) = this
                s5.isMatch(candidate)
            }
            is io.github.kotlinmania.regexautomata.meta.Regex -> {
                val (s6) = this
                s6.isMatch(candidate)
            }
        }

    public open fun matchesInto(candidate: Candidate, matches: Vec<Int, Global>) {
        when (this) {
            is io.github.kotlinmania.regexsyntax.ast.Literal -> {
                val (s) = this
                s.matchesInto(candidate, matches)
            }
            is GlobSetMatchStrategy.BasenameLiteral -> {
                val (s1) = this
                s1.matchesInto(candidate, matches)
            }
            is GlobSetMatchStrategy.Extension -> {
                val (s2) = this
                s2.matchesInto(candidate, matches)
            }
            is GlobSetMatchStrategy.Prefix -> {
                val (s3) = this
                s3.matchesInto(candidate, matches)
            }
            is GlobSetMatchStrategy.Suffix -> {
                val (s4) = this
                s4.matchesInto(candidate, matches)
            }
            is GlobSetMatchStrategy.RequiredExtension -> {
                val (s5) = this
                s5.matchesInto(candidate, matches)
            }
            is io.github.kotlinmania.regexautomata.meta.Regex -> {
                val (s6) = this
                s6.matchesInto(candidate, matches)
            }
        }
    }
}

public typealias PatternSetPoolFn = () -> PatternSet
