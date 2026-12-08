// port-lint: source glob.rs
package io.github.kotlinmania.globset.glob

import io.github.kotlinmania.globset.Candidate
import io.github.kotlinmania.globset.Error
import io.github.kotlinmania.globset.ErrorKind
import io.github.kotlinmania.globset.newRegex
import io.github.kotlinmania.regexautomata.meta.Regex
import io.github.kotlinmania.regexsyntax.escapeInto
import io.github.kotlinmania.rustlang.alloc.alloc.Global
import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
import io.github.kotlinmania.rustlang.alloc.vec.Vec
import io.github.kotlinmania.rustlang.alloc.vec.new
import io.github.kotlinmania.rustlang.core.clone.clone
import io.github.kotlinmania.rustlang.core.convert.AsRef
import io.github.kotlinmania.rustlang.core.fmt.DebugStruct
import io.github.kotlinmania.rustlang.core.fmt.DebugTuple
import io.github.kotlinmania.rustlang.core.fmt.fmt
import io.github.kotlinmania.rustlang.core.iter.adapters.peekable.Peekable
import io.github.kotlinmania.rustlang.core.mem.get
import io.github.kotlinmania.rustlang.core.ops.range.Bound
import io.github.kotlinmania.rustlang.core.ops.range.RangeBounds
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.rustlang.core.str.len
import io.github.kotlinmania.rustlang.core.str.rustChars
import io.github.kotlinmania.rustlang.std.path.Path
import io.github.kotlinmania.rustlang.std.str.Chars

/**
 * Describes a matching strategy for a particular pattern.
 *
 * This provides a way to more quickly determine whether a pattern matches
 * a particular file path in a way that scales with a large number of
 * patterns. For example, if many patterns are of the form `*.ext`, then it's
 * possible to test whether any of those patterns matches by looking up a
 * file path's extension in a hash table.
 */
public sealed class MatchStrategy {
    /**
     * A pattern matches if and only if the entire file path matches this
     * literal string.
     */
    public data class Literal(public var value: RustAllocString) : MatchStrategy()
    /**
     * A pattern matches if and only if the file path's basename matches this
     * literal string.
     */
    public data class BasenameLiteral(public var value: RustAllocString) : MatchStrategy()
    /**
     * A pattern matches if and only if the file path's extension matches this
     * literal string.
     */
    public data class Extension(public var value: RustAllocString) : MatchStrategy()
    /**
     * A pattern matches if and only if this prefix literal is a prefix of the
     * candidate file path.
     */
    public data class Prefix(public var value: RustAllocString) : MatchStrategy()
    /**
     * A pattern matches if and only if this prefix literal is a prefix of the
     * candidate file path.
     *
     * An exception: if `component` is true, then `suffix` must appear at the
     * beginning of a file path or immediately following a `/`.
     */
    public data class Suffix(public var suffix: RustAllocString, public var component: Boolean) : MatchStrategy()
    /**
     * A pattern matches only if the given extension matches the file path's
     * extension. Note that this is a necessary but NOT sufficient criterion.
     * Namely, if the extension matches, then a full regex search is still
     * required.
     */
    public data class RequiredExtension(public var value: RustAllocString) : MatchStrategy()
    /**
     * A regex needs to be used for matching.
     */
    public data object Regex : MatchStrategy()

    public fun rustEquals(other: MatchStrategy): Boolean = this == other

    public companion object {
        /**
         * Returns a matching strategy for the given pattern.
         */
        public fun new(pat: Glob): MatchStrategy =
            when (val matchVal5 = pat.basenameLiteral()) {
                null -> {
                    when (val matchVal4 = pat.literal()) {
                        null -> {
                            when (val matchVal3 = pat.ext()) {
                                null -> {
                                    when (val matchVal2 = pat.prefix()) {
                                        null -> {
                                            when (val matchVal1 = pat.suffix()) {
                                                null -> {
                                                    when (val matchVal = pat.requiredExt()) {
                                                        null -> {
                                                            MatchStrategy.Regex
                                                        }
                                                        else -> {
                                                            val ext = matchVal
                                                            MatchStrategy.RequiredExtension(ext)
                                                        }
                                                    }
                                                }
                                                else -> {
                                                    val suffix = matchVal1.first
                                                    val component = matchVal1.second
                                                    MatchStrategy.Suffix(suffix = suffix, component = component)
                                                }
                                            }
                                        }
                                        else -> {
                                            val prefix = matchVal2
                                            MatchStrategy.Prefix(prefix)
                                        }
                                    }
                                }
                                else -> {
                                    val ext1 = matchVal3
                                    MatchStrategy.Extension(ext1)
                                }
                            }
                        }
                        else -> {
                            val lit = matchVal4
                            MatchStrategy.Literal(lit)
                        }
                    }
                }
                else -> {
                    val lit1 = matchVal5
                    MatchStrategy.BasenameLiteral(lit1)
                }
            }
    }
}

/**
 * Glob represents a successfully parsed shell glob pattern.
 *
 * It cannot be used directly to match file paths, but it can be converted
 * to a regular expression string or a matcher.
 */
public open class Glob(
    internal var glob: RustAllocString,
    public var re: RustAllocString,
    public var opts: GlobOptions,
    public var tokens: Tokens,
) : AsRef<Glob> {
    public open fun clone(): Glob = Glob(glob, re, opts, tokens)

    public override fun asRef(): Glob = this

    public open fun eq(other: Glob): Boolean = this.glob == other.glob && this.opts == other.opts

    public override fun hashCode(): Int {
        var state = 0
        state = 31 * state + (this.glob).hashCode()
        state = 31 * state + (this.opts).hashCode()
        return state
    }

    public open fun fmt(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> =
        if (f.alternate()) {
            run { DebugStruct(f, "Glob").field("glob", this.glob).field("re", this.re).field("opts", this.opts).field("tokens", this.tokens).finish(); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
        } else {
            run { DebugTuple(f, "Glob").field(this.glob).finish(); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
        }

    public open fun fmtDisplay(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> = this.glob.fmt(f)

    /**
     * Returns a matcher for this pattern.
     */
    public open fun compileMatcher(): GlobMatcher {
        val re = newRegex(this.re).expect("regex compilation shouldn't fail")
        return GlobMatcher(pat = this.clone(), re = re)
    }

    /**
     * Returns the original glob pattern used to build this pattern.
     */
    public open fun glob(): String = this.glob.asStr()

    /**
     * Returns the regular expression string for this glob.
     *
     * Note that regular expressions for globs are intended to be matched on
     * arbitrary bytes (`[UByte]`) instead of Unicode strings (`String`). In
     * particular, globs are frequently used on file paths, where there is no
     * general guarantee that file paths are themselves valid UTF-8. As a
     * result, callers will need to ensure that they are using a regex API
     * that can match on arbitrary bytes. For example, the
     * [`regex`](https://crates.io/regex)
     * crate's
     * [`Regex`](https://docs.rs/regex/ * /regex/struct.Regex.html)
     * API is not suitable for this since it matches on `String`, but its
     * [`bytes.Regex`](https://docs.rs/regex/ * /regex/bytes/struct.Regex.html)
     * API is suitable for this.
     */
    public open fun regex(): String = this.re.asStr()

    /**
     * Returns the pattern as a literal if and only if the pattern must match
     * an entire path exactly.
     *
     * The basic format of these patterns is `( literal )`.
     */
    public open fun literal(): RustAllocString? {
        if (this.opts.caseInsensitive) {
            return null
        }
        val lit = RustAllocString.new()
        for (t in this.tokens) {
            val c = when (val tryVariant = t) { is Token.Literal -> tryVariant.value; else -> return null }
            lit.push(c)
        }
        return if (lit.isEmpty()) {
            null
        } else {
            lit
        }
    }

    /**
     * Returns an extension if this pattern matches a file path if and only
     * if the file path has the extension returned.
     *
     * Note that this extension returned differs from the extension that
     * std.path.Path.extension returns. Namely, this extension includes
     * the '.'. Also, paths like `.rs` are considered to have an extension
     * of `.rs`.
     */
    public open fun ext(): RustAllocString? {
        if (this.opts.caseInsensitive) {
            return null
        }
        val start =
            when ((this.tokens.deref().get(0) ?: return null)) {
                Token.RecursivePrefix -> 1
                else -> 0
            }
        when ((this.tokens.deref().get(start) ?: return null)) {
            Token.ZeroOrMore -> {
                // If there was no recursive prefix, then we only permit
                // `*` if `*` can match a `/`. For example, if `*` can't
                // match `/`, then `*.c` doesn't match `foo / bar.c`.
                if (start == 0 && this.opts.literalSeparator) {
                    return null
                }
            }
            else -> { return null }
        }
        run {
            val matchVal = (this.tokens.deref().get(start + 1) ?: return null)
            when {
                matchVal is Token.Literal && matchVal.value == '.' -> {}
                else -> { return null }
            }
        }
        val lit = RustAllocString.from(".")
        for (t in this.tokens[start + 2 until this.tokens.size].iter()) {
            when {
                t is Token.Literal && t.value == '.' -> { return null }
                t is Token.Literal && t.value == '/' -> { return null }
                t is Token.Literal -> {
                    val (c) = t
                    lit.push(c)
                }
                else -> { return null }
            }
        }
        return if (lit.isEmpty()) {
            null
        } else {
            lit
        }
    }

    /**
     * This is like `ext`, but returns an extension even if it isn't sufficient
     * to imply a match. Namely, if an extension is returned, then it is
     * necessary but not sufficient for a match.
     */
    public open fun requiredExt(): RustAllocString? {
        if (this.opts.caseInsensitive) {
            return null
        }
        // We don't care at all about the beginning of this pattern. All we
        // need to check for is if it ends with a literal of the form `.ext`.
        val ext: Vec<Char, Global> = Vec.new<Char>()
        // built in reverse
        for (t in this.tokens.iter().asReversed()) {
            when {
                t is Token.Literal && t.value == '/' -> { return null }
                t is Token.Literal -> {
                    val (c) = t
                    ext.push(c)
                    if (c == '.') {
                        break
                    }
                }
                else -> { return null }
            }
        }
        return if (ext.last() != '.') {
            null
        } else {
            ext.reverse()
            ArrayDeque(ext.asSlice()).toMutableList()
        }
    }

    /**
     * Returns a literal prefix of this pattern if the entire pattern matches
     * if the literal prefix matches.
     */
    public open fun prefix(): RustAllocString? {
        if (this.opts.caseInsensitive) {
            return null
        }
        val (end, needSep) =
            when ((this.tokens.last() ?: return null)) {
                Token.ZeroOrMore -> {
                    if (this.opts.literalSeparator) {
                        // If a trailing `*` can't match a `/`, then we can't
                        // assume a match of the prefix corresponds to a match
                        // of the overall pattern. e.g., `foo/ *` with
                        // `literalSeparator` enabled matches `foo / bar` but not
                        // `foo / bar / baz`, even though `foo / bar / baz` has a `foo /`
                        // literal prefix.
                        return null
                    }
                    Pair(this.tokens.len() - 1, false)
                }
                Token.RecursiveSuffix -> Pair(this.tokens.len() - 1, true)
                else -> Pair(this.tokens.len(), false)
            }
        val lit = RustAllocString.new()
        for (t in this.tokens[0 until end]) {
            val c = when (val tryVariant = t) { is Token.Literal -> tryVariant.value; else -> return null }
            lit.push(c)
        }
        if (needSep) {
            lit.push('/')
        }
        return if (lit.isEmpty()) {
            null
        } else {
            lit
        }
    }

    /**
     * Returns a literal suffix of this pattern if the entire pattern matches
     * if the literal suffix matches.
     *
     * If a literal suffix is returned and it must match either the entire
     * file path or be preceded by a `/`, then also return true. This happens
     * with a pattern like `* * / foo / bar`. Namely, this pattern matches
     * `foo / bar` and `baz / foo / bar`, but not `foofoo / bar`. In this case, the
     * suffix returned is `/ foo / bar` (but should match the entire path
     * `foo / bar`).
     *
     * When this returns true, the suffix literal is guaranteed to start with
     * a `/`.
     */
    public open fun suffix(): Pair<RustAllocString, Boolean>? {
        if (this.opts.caseInsensitive) {
            return null
        }
        val lit = RustAllocString.new()
        val (start, entire) =
            when ((this.tokens.deref().get(0) ?: return null)) {
                Token.RecursivePrefix -> {
                    // We only care if this follows a path component if the next
                    // token is a literal.
                    when (val matchVal = this.tokens.deref().get(1)) {
                        is Token.Literal -> {
                            lit.push('/')
                            Pair(1, true)
                        }
                        else -> {
                            Pair(1, false)
                        }
                    }
                }
                else -> Pair(0, false)
            }
        val start1 =
            when ((this.tokens.deref().get(start) ?: return null)) {
                Token.ZeroOrMore -> {
                    // If literalSeparator is enabled, then a `*` can't
                    // necessarily match everything, so reporting a suffix match
                    // as a match of the pattern would be a false positive.
                    if (this.opts.literalSeparator) {
                        return null
                    }
                    start + 1
                }
                else -> start
            }
        for (t in this.tokens[start1 until this.tokens.size]) {
            val c = when (val tryVariant = t) { is Token.Literal -> tryVariant.value; else -> return null }
            lit.push(c)
        }
        return if (lit.isEmpty() || lit == "/") {
            null
        } else {
            Pair(lit, entire)
        }
    }

    /**
     * If this pattern only needs to inspect the basename of a file path,
     * then the tokens corresponding to only the basename match are returned.
     *
     * For example, given a pattern of `** / *.foo`, only the tokens
     * corresponding to `*.foo` are returned.
     *
     * Note that this will return None if any match of the basename tokens
     * doesn't correspond to a match of the entire pattern. For example, the
     * glob `foo` only matches when a file path has a basename of `foo`, but
     * doesn't *always* match when a file path has a basename of `foo`. e.g.,
     * `foo` doesn't match `abc / foo`.
     */
    public open fun basenameTokens(): List<Token>? {
        if (this.opts.caseInsensitive) {
            return null
        }
        val start =
            when ((this.tokens.deref().get(0) ?: return null)) {
                Token.RecursivePrefix -> 1
                else -> {
                    // With nothing to gobble up the parent portion of a path,
                    // we can't assume that matching on only the basename is
                    // correct.
                    return null
                }
            }
        if (this.tokens[start until this.tokens.size].isEmpty()) {
            return null
        }
        for (t in this.tokens[start until this.tokens.size].iter()) {
            when {
                t is Token.Literal && t.value == '/' -> { return null }
                t is Token.Literal -> {}
                // OK
                t == Token.Any || t == Token.ZeroOrMore -> {
                    if (!this.opts.literalSeparator) {
                        // In this case, `*` and `?` can match a path
                        // separator, which means this could reach outside
                        // the basename.
                        return null
                    }
                }
                t == Token.RecursivePrefix || t == Token.RecursiveSuffix || t == Token.RecursiveZeroOrMore -> {
                    return null
                }
                t is Token.Class -> {
                    // We *could* be a little smarter here, but either one
                    // of these is going to prevent our literal optimizations
                    // anyway, so give up.
                    return null
                }
                t is Token.Alternates -> {
                    return null
                }
                else -> error("unreachable")
            }
        }
        return this.tokens[start until this.tokens.size]
    }

    /**
     * Returns the pattern as a literal if and only if the pattern exclusively
     * matches the basename of a file path *and* is a literal.
     *
     * The basic format of these patterns is `* * / ( literal )`, where `( literal )`
     * does not contain a path separator.
     */
    public open fun basenameLiteral(): RustAllocString? {
        val tokens = (this.basenameTokens() ?: return null)
        val lit = RustAllocString.new()
        for (t in tokens) {
            val c = when (val tryVariant = t) { is Token.Literal -> tryVariant.value; else -> return null }
            lit.push(c)
        }
        return lit
    }

    public companion object {
        public fun fromStr(glob: String): Result<Glob, Error> = Glob.new(glob)

        /**
         * Builds a new pattern with default options.
         */
        public fun new(glob: String): Result<Glob, Error> = GlobBuilder.new(glob).build()
    }
}

/**
 * A matcher for a single pattern.
 */
public open class GlobMatcher(
    /**
     * The underlying pattern.
     */
    public var pat: Glob,
    /**
     * The pattern, as a compiled regex.
     */
    public var re: Regex,
) {
    public open fun clone(): GlobMatcher = GlobMatcher(pat, re)

    /**
     * Tests whether the given path matches this pattern or not.
     */
    public open fun isMatch(path: Path): Boolean = this.isMatchCandidate(Candidate.new(path))

    /**
     * Tests whether the given path matches this pattern or not.
     */
    public open fun isMatchCandidate(path: Candidate): Boolean = this.re.isMatch(path.path)

    /**
     * Returns the `Glob` used to compile this matcher.
     */
    public open fun glob(): Glob = this.pat

    public companion object
}

/**
 * A builder for a pattern.
 *
 * This builder enables configuring the match semantics of a pattern. For
 * example, one can make matching case insensitive.
 *
 * The scope `a` refers to the scope of the pattern string.
 */
public open class GlobBuilder(
    /**
     * The glob pattern to compile.
     */
    public var glob: String,
    /**
     * Options for the pattern.
     */
    public var opts: GlobOptions,
) {
    public open fun clone(): GlobBuilder = GlobBuilder(glob, opts)

    /**
     * Parses and builds the pattern.
     */
    public open fun build(): Result<Glob, Error> {
        val p = Parser(glob = this.glob, alternatesStack = Vec.new(), branches = Vec.from(listOf(Tokens.default())), chars = this.glob.rustChars().peekable(), prev = null, cur = null, foundUnclosedClass = false, opts = this.opts)
        when (val tryResult = p.parse()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Glob, Error>(tryResult.errValue()) }
        return if (p.branches.isEmpty()) {
            // OK because of how the the branches/alternateStack are managed.
            // If we end up here, then there *must* be a bug in the parser
            // somewhere.
            error("unreachable")
        } else if (p.branches.len() > 1) {
            Result.Err<Glob, Error>(Error(glob = RustAllocString.from(this.glob).asStr(), kind = ErrorKind.UnclosedAlternates))
        } else {
            val tokens = p.branches.pop()!!
            Result.Ok<Glob, Error>(Glob(glob = RustAllocString.from(this.glob), re = tokens.toRegexWith(this.opts), opts = this.opts, tokens = tokens))
        }
    }

    /**
     * Toggle whether the pattern matches case insensitively or not.
     *
     * This is disabled by default.
     */
    public open fun caseInsensitive(yes: Boolean): GlobBuilder {
        this.opts.caseInsensitive = yes
        return this
    }

    /**
     * Toggle whether a literal `/` is required to match a path separator.
     *
     * By default this is false: `*` and `?` will match `/`.
     */
    public open fun literalSeparator(yes: Boolean): GlobBuilder {
        this.opts.literalSeparator = yes
        return this
    }

    /**
     * When enabled, a back slash (`\`) may be used to escape
     * special characters in a glob pattern. Additionally, this will
     * prevent `\` from being interpreted as a path separator on all
     * platforms.
     *
     * This is enabled by default on platforms where `\` is not a
     * path separator and disabled by default on platforms where `\`
     * is a path separator.
     */
    public open fun backslashEscape(yes: Boolean): GlobBuilder {
        this.opts.backslashEscape = yes
        return this
    }

    /**
     * Toggle whether an empty pattern in a list of alternates is accepted.
     *
     * For example, if this is set then the glob `foo ( ,.txt )` will match both
     * `foo` and `foo.txt`.
     *
     * By default this is false.
     */
    public open fun emptyAlternates(yes: Boolean): GlobBuilder {
        this.opts.emptyAlternates = yes
        return this
    }

    /**
     * Toggle whether unclosed character classes are allowed. When allowed,
     * a `[` without a matching `]` is treated literally instead of resulting
     * in a parse error.
     *
     * For example, if this is set then the glob `[abc` will be treated as the
     * literal string `[abc` instead of returning an error.
     *
     * By default, this is false. Generally speaking, enabling this leads to
     * worse failure modes since the glob parser becomes more permissive. You
     * might want to enable this when compatibility (e.g., with POSIX glob
     * implementations) is more important than good error messages.
     */
    public open fun allowUnclosedClass(yes: Boolean): GlobBuilder {
        this.opts.allowUnclosedClass = yes
        return this
    }

    public companion object {
        /**
         * Create a new builder for the pattern given.
         *
         * The pattern is not compiled until `build` is called.
         */
        public fun new(glob: String): GlobBuilder = GlobBuilder(glob = glob, opts = GlobOptions.default())
    }
}

public open class GlobOptions(
    /**
     * Whether to match case insensitively.
     */
    public var caseInsensitive: Boolean,
    /**
     * Whether to require a literal separator to match a separator in a file
     * path. e.g., when enabled, `*` won't match `/`.
     */
    public var literalSeparator: Boolean,
    /**
     * Whether or not to use `\` to escape special characters.
     * e.g., when enabled, `\*` will match a literal `*`.
     */
    public var backslashEscape: Boolean,
    /**
     * Whether or not an empty case in an alternate will be removed.
     * e.g., when enabled, `( , a )` will match "" and "a".
     */
    public var emptyAlternates: Boolean,
    /**
     * Whether or not an unclosed character class is allowed. When an unclosed
     * character class is found, the opening `[` is treated as a literal `[`.
     * When this isn't enabled, an opening `[` without a corresponding `]` is
     * treated as an error.
     */
    public var allowUnclosedClass: Boolean,
) {
    public open fun clone(): GlobOptions = GlobOptions(caseInsensitive, literalSeparator, backslashEscape, emptyAlternates, allowUnclosedClass)

    public companion object {
        public fun default(): GlobOptions = GlobOptions(caseInsensitive = false, literalSeparator = false, backslashEscape = !isSeparator('\\'), emptyAlternates = false, allowUnclosedClass = false)
    }
}

public open class Tokens internal constructor(
    valueCtorArg: Vec<Token, Global>,
) {
    public var value: Vec<Token, Global> = valueCtorArg
        internal set

    public var field0: Vec<Token, Global>
        get() = value
        set(v) {
            value = v
        }

    public open fun clone(): Tokens = Tokens(value)

    public open fun deref(): Vec<Token, Global> = this.value

    public open fun derefMut(): Vec<Token, Global> = this.value

    /**
     * Convert this pattern to a string that is guaranteed to be a valid
     * regular expression and will represent the matching semantics of this
     * glob pattern and the options given.
     */
    public open fun toRegexWith(options: GlobOptions): RustAllocString {
        val re = RustAllocString.new()
        re.pushStr("(?-u)")
        if (options.caseInsensitive) {
            re.pushStr("(?i)")
        }
        re.push('^')
        // Special case. If the entire glob is just `* *`, then it should match
        // everything.
        if (this.len() == 1 && this[0] == Token.RecursivePrefix) {
            re.pushStr(".*")
            re.push('$')
            return re
        }
        this.tokensToRegex(options, this, re)
        re.push('$')
        return re
    }

    public open fun tokensToRegex(options: GlobOptions, tokens: List<Token>, re: RustAllocString) {
        for (tok in ArrayDeque(tokens)) {
            when (tok) {
                is Token.Literal -> {
                    val (c) = tok
                    re.pushStr(charToEscapedLiteral(c).asStr())
                }
                Token.Any -> {
                    if (options.literalSeparator) {
                        re.pushStr("[^/]")
                    } else {
                        re.pushStr(".")
                    }
                }
                Token.ZeroOrMore -> {
                    if (options.literalSeparator) {
                        re.pushStr("[^/]*")
                    } else {
                        re.pushStr(".*")
                    }
                }
                Token.RecursivePrefix -> {
                    re.pushStr("(?:/?|.*/)")
                }
                Token.RecursiveSuffix -> {
                    re.pushStr("/.*")
                }
                Token.RecursiveZeroOrMore -> {
                    re.pushStr("(?:/|/.*/)")
                }
                is Token.Class -> {
                    val negated = tok.negated
                    val ranges = tok.ranges
                    re.push('[')
                    if (negated) {
                        re.push('^')
                    }
                    for (r in ranges) {
                        if (r.value == r.field1) {
                            // Not strictly necessary, but nicer to look at.
                            re.pushStr(charToEscapedLiteral(r.value).asStr())
                        } else {
                            re.pushStr(charToEscapedLiteral(r.value).asStr())
                            re.push('-')
                            re.pushStr(charToEscapedLiteral(r.field1).asStr())
                        }
                    }
                    re.push(']')
                }
                is Token.Alternates -> {
                    val (patterns) = tok
                    val parts = Vec.new()
                    for (pat in patterns) {
                        val altre = RustAllocString.new()
                        this.tokensToRegex(options, pat, altre)
                        if (!altre.isEmpty() || options.emptyAlternates) {
                            parts.push(altre)
                        }
                    }
                    // It is possible to have an empty set in which case the
                    // resulting alternation '()' would be an error.
                    if (!parts.isEmpty()) {
                        re.pushStr("(?:")
                        re.pushStr(parts.join("|"))
                        re.push(')')
                    }
                }
            }
        }
    }

    public companion object {
        public operator fun invoke(
            value: Vec<Token, Global>,
        ): Tokens = Tokens(
            valueCtorArg = value,
        )

        public fun default(): Tokens = Tokens(Vec.new())
    }
}

public sealed class Token {
    public data class Literal(public var value: Char) : Token()
    public data object Any : Token()
    public data object ZeroOrMore : Token()
    public data object RecursivePrefix : Token()
    public data object RecursiveSuffix : Token()
    public data object RecursiveZeroOrMore : Token()
    public class Class internal constructor(public var negated: Boolean, rangesCtorArg: Vec<Pair<Char, Char>, Global>) : Token() {
        public var ranges: Vec<Pair<Char, Char>, Global> = rangesCtorArg
            internal set

        public operator fun component1(): Boolean = this.negated

        public operator fun component2(): Vec<Pair<Char, Char>, Global> = this.ranges

        public fun copy(negated: Boolean = this.negated, ranges: Vec<Pair<Char, Char>, Global> = this.ranges): Class = Class(negated = negated, rangesCtorArg = ranges)

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Class) return false
            if (this.negated != other.negated) return false
            if (this.ranges != other.ranges) return false
            return true
        }

        override fun hashCode(): Int {
            var result = this.negated.hashCode()
            result = 31 * result + this.ranges.hashCode()
            return result
        }

        public companion object {
            public operator fun invoke(
                negated: Boolean,
                ranges: Vec<Pair<Char, Char>, Global>,
            ): Class = Class(
                negated = negated,
                rangesCtorArg = ranges,
            )
        }
    }
    public class Alternates internal constructor(valueCtorArg: Vec<Tokens, Global>) : Token() {
        public var value: Vec<Tokens, Global> = valueCtorArg
            internal set

        public operator fun component1(): Vec<Tokens, Global> = this.value

        public fun copy(value: Vec<Tokens, Global> = this.value): Alternates = Alternates(valueCtorArg = value)

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Alternates) return false
            if (this.value != other.value) return false
            return true
        }

        override fun hashCode(): Int = this.value.hashCode()

        public companion object {
            public operator fun invoke(
                value: Vec<Tokens, Global>,
            ): Alternates = Alternates(
                valueCtorArg = value,
            )
        }
    }

    public fun rustEquals(other: Token): Boolean = this == other
}

/**
 * Convert a Unicode scalar value to an escaped string suitable for use as
 * a literal in a non-Unicode regex.
 */
internal fun charToEscapedLiteral(c: Char): RustAllocString {
    val buf = MutableList(4) { 0 }
    val bytes = c.encodeUtf8(buf).encodeToByteArray().map { it.toUByte() }
    return bytesToEscapedLiteral(bytes)
}

/**
 * Converts an arbitrary sequence of bytes to a UTF-8 string. All non-ASCII
 * code units are converted to their escaped form.
 */
internal fun bytesToEscapedLiteral(bs: List<UByte>): RustAllocString {
    val s = RustAllocString.withCapacity(bs.size)
    for (b in bs) {
        if (b <= 0x7Fu.toUByte()) {
            escapeInto(b.toInt().toChar().encodeUtf8(MutableList(4) { 0 }), s)
        } else {
            s.pushStr("\\x$b")
        }
    }
    return s
}

public open class Parser internal constructor(
    /**
     * The glob to parse.
     */
    public var glob: String,
    alternatesStackCtorArg: Vec<Int, Global>,
    branchesCtorArg: Vec<Tokens, Global>,
    charsCtorArg: Peekable<Chars>,
    /**
     * The previous character seen.
     */
    public var prev: Char?,
    /**
     * The current character.
     */
    public var cur: Char?,
    /**
     * Whether we failed to find a closing `]` for a character
     * class. This can only be true when `GlobOptions.allowUnclosedClass`
     * is enabled. When enabled, it is impossible to ever parse another
     * character class with this glob. That's because classes cannot be
     * nested *and* the only way this happens is when there is never a `]`.
     *
     * We track this state so that we don't end up spending quadratic time
     * trying to parse something like `[[[[[[[[[[[[[[[[[[[[[[[...`.
     */
    public var foundUnclosedClass: Boolean,
    /**
     * Glob options, which may influence parsing.
     */
    public var opts: GlobOptions,
) {
    /**
     * Marks the index in `stack` where the alternation started.
     */
    public var alternatesStack: Vec<Int, Global> = alternatesStackCtorArg
        internal set

    /**
     * The set of active alternation branches being parsed.
     * Tokens are added to the end of the last one.
     */
    public var branches: Vec<Tokens, Global> = branchesCtorArg
        internal set

    /**
     * A character iterator over the glob pattern to parse.
     */
    public var chars: Peekable<Chars> = charsCtorArg
        internal set

    public open fun error(kind: ErrorKind): Error = Error(glob = RustAllocString.from(this.glob).asStr(), kind = kind)

    public open fun parse(): Result<Unit, Error> {
        while (true) {
            val matchVal = this.bump()
            if (matchVal == null) break
            val c = matchVal
            when {
                c == '?' -> when (val tryResult = this.pushToken(Token.Any)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                c == '*' -> when (val tryResult = this.parseStar()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                c == '[' && !this.foundUnclosedClass -> when (val tryResult = this.parseClass()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                c == '{' -> when (val tryResult = this.pushAlternate()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                c == '}' -> when (val tryResult = this.popAlternate()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                c == ',' -> when (val tryResult = this.parseComma()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                c == '\\' -> when (val tryResult = this.parseBackslash()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                else -> {
                    val c1 = c
                    when (val tryResult = this.pushToken(Token.Literal(c1))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                }
            }
        }
        return Result.Ok<Unit, Error>(Unit)
    }

    public open fun pushAlternate(): Result<Unit, Error> {
        this.alternatesStack.push(this.branches.len())
        this.branches.push(Tokens.default())
        return Result.Ok<Unit, Error>(Unit)
    }

    public open fun popAlternate(): Result<Unit, Error> {
        val start = this.alternatesStack.pop() ?: return Result.Err<Unit, Error>(this.error(ErrorKind.UnopenedAlternates))
        check(start <= this.branches.len())
        val alts = Token.Alternates(Vec.from(this.branches.drain(run { val rStart: Int = start; object : RangeBounds<Int> { override fun startBound(): Bound<Int> = Bound.Included(rStart); override fun endBound(): Bound<Int> = Bound.Unbounded() } }).toList()))
        when (val tryResult = this.pushToken(alts)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        return Result.Ok<Unit, Error>(Unit)
    }

    public open fun pushToken(tok: Token): Result<Unit, Error> {
        when (val matchVal = this.branches.last()) {
            null -> {}
            else -> {
                val pat = matchVal
                return Result.Ok<Unit, Error>(pat.push(tok))
            }
        }
        return Result.Err<Unit, Error>(this.error(ErrorKind.UnopenedAlternates))
    }

    public open fun popToken(): Result<Token, Error> {
        when (val matchVal = this.branches.last()) {
            null -> {}
            else -> {
                val pat = matchVal
                return Result.Ok<Token, Error>(pat.pop()!!)
            }
        }
        return Result.Err<Token, Error>(this.error(ErrorKind.UnopenedAlternates))
    }

    public open fun haveTokens(): Result<Boolean, Error> =
        when (val matchVal = this.branches.last()) {
            null -> Result.Err<Boolean, Error>(this.error(ErrorKind.UnopenedAlternates))
            else -> {
                val pat = matchVal
                Result.Ok<Boolean, Error>(!pat.isEmpty())
            }
        }

    public open fun parseComma(): Result<Unit, Error> {
        // If we aren't inside a group alternation, then don't
        // treat commas specially. Otherwise, we need to start
        // a new alternate branch.
        return if (this.alternatesStack.isEmpty()) {
            this.pushToken(Token.Literal(','))
        } else {
            Result.Ok<Unit, Error>(this.branches.push(Tokens.default()))
        }
    }

    public open fun parseBackslash(): Result<Unit, Error> =
        if (this.opts.backslashEscape) {
            when (val matchVal = this.bump()) {
                null -> Result.Err<Unit, Error>(this.error(ErrorKind.DanglingEscape))
                else -> {
                    val c = matchVal
                    this.pushToken(Token.Literal(c))
                }
            }
        } else if (isSeparator('\\')) {
            // Normalize all patterns to use / as a separator.
            this.pushToken(Token.Literal('/'))
        } else {
            this.pushToken(Token.Literal('\\'))
        }

    public open fun parseStar(): Result<Unit, Error> {
        val prev = this.prev
        if (this.peek() != '*') {
            when (val tryResult = this.pushToken(Token.ZeroOrMore)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            return Result.Ok<Unit, Error>(Unit)
        }
        check(this.bump() == '*')
        if (!when (val tryResult = this.haveTokens()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }) {
            if (!(this.peek()?.let(isSeparator) ?: true)) {
                when (val tryResult = this.pushToken(Token.ZeroOrMore)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                when (val tryResult = this.pushToken(Token.ZeroOrMore)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            } else {
                when (val tryResult = this.pushToken(Token.RecursivePrefix)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                check((this.bump()?.let(isSeparator) ?: true))
            }
            return Result.Ok<Unit, Error>(Unit)
        }
        if (!(prev?.let(isSeparator) ?: false)) {
            if (this.branches.len() <= 1 || (prev != ',' && prev != '{')) {
                when (val tryResult = this.pushToken(Token.ZeroOrMore)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                when (val tryResult = this.pushToken(Token.ZeroOrMore)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                return Result.Ok<Unit, Error>(Unit)
            }
        }
        val isSuffix =
            run {
                val matchVal = this.peek()
                when {
                    matchVal == null -> {
                        check(this.bump() == null)
                        true
                    }
                    matchVal != null && matchVal == ',' && this.branches.len() >= 2 -> true
                    matchVal != null && matchVal == '}' && this.branches.len() >= 2 -> true
                    matchVal != null && isSeparator(matchVal) -> {
                        check((this.bump()?.let(isSeparator) ?: false))
                        false
                    }
                    else -> {
                        when (val tryResult = this.pushToken(Token.ZeroOrMore)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                        when (val tryResult = this.pushToken(Token.ZeroOrMore)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                        return Result.Ok<Unit, Error>(Unit)
                    }
                }
            }
        when (when (val tryResult = this.popToken()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }) {
            Token.RecursivePrefix -> {
                when (val tryResult = this.pushToken(Token.RecursivePrefix)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            }
            Token.RecursiveSuffix -> {
                when (val tryResult = this.pushToken(Token.RecursiveSuffix)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            }
            else -> {
                if (isSuffix) {
                    when (val tryResult = this.pushToken(Token.RecursiveSuffix)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                } else {
                    when (val tryResult = this.pushToken(Token.RecursiveZeroOrMore)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                }
            }
        }
        return Result.Ok<Unit, Error>(Unit)
    }

    public open fun parseClass(): Result<Unit, Error> {
        fun addToLastRange(glob: String, r: Pair<Char, Char>, add: Char): Result<Unit, Error> {
            r = r.copy(second = add)
            return if (r.second < r.first) {
                Result.Err<Unit, Error>(Error(glob = RustAllocString.from(glob).asStr(), kind = ErrorKind.InvalidRange(r.first, r.second)))
            } else {
                Result.Ok<Unit, Error>(Unit)
            }
        }
        // Save parser state for potential rollback to literal '[' parsing.
        val savedChars = this.chars.clone()
        val savedPrev = this.prev
        val savedCur = this.cur
        val ranges = Vec.new<Pair<Char, Char>>()
        val negated =
            when (this.chars.peek()) {
                '!' -> {
                    val bump = this.bump()
                    check(bump == '!' || bump == '^')
                    true
                }
                '^' -> {
                    val bump1 = this.bump()
                    check(bump1 == '!' || bump1 == '^')
                    true
                }
                else -> false
            }
        var first = true
        var inRange = false
        while (true) {
            val c = this.bump() ?: return if (this.opts.allowUnclosedClass == true) {
    this.chars = savedChars
    this.cur = savedCur
    this.prev = savedPrev
    this.foundUnclosedClass = true
    this.pushToken(Token.Literal('['))
} else {
    Result.Err<Unit, Error>(this.error(ErrorKind.UnclosedClass))
}
            when (c) {
                ']' -> {
                    if (first) {
                        ranges.push(Pair(']', ']'))
                    } else {
                        break
                    }
                }
                '-' -> {
                    if (first) {
                        ranges.push(Pair('-', '-'))
                    } else if (inRange) {
                        // invariant: inRange is only set when there is
                        // already at least one character seen.
                        val r = ranges.last()!!
                        when (val tryResult = addToLastRange(this.glob, r, '-')) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                        inRange = false
                    } else {
                        check(!ranges.isEmpty())
                        inRange = true
                    }
                }
                else -> {
                    val c1 = c
                    if (inRange) {
                        // invariant: inRange is only set when there is
                        // already at least one character seen.
                        when (val tryResult = addToLastRange(this.glob, ranges.last()!!, c1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                    } else {
                        ranges.push(Pair(c1, c1))
                    }
                    inRange = false
                }
            }
            first = false
        }
        if (inRange) {
            // Means that the last character in the class was a '-', so add
            // it as a literal.
            ranges.push(Pair('-', '-'))
        }
        return this.pushToken(Token.Class(negated = negated, ranges = ranges))
    }

    public open fun bump(): Char? {
        this.prev = this.cur
        this.cur = this.chars.next()
        return this.cur
    }

    public open fun peek(): Char? = this.chars.peek()

    public companion object {
        public operator fun invoke(
            glob: String,
            alternatesStack: Vec<Int, Global>,
            branches: Vec<Tokens, Global>,
            chars: Peekable<Chars>,
            prev: Char?,
            cur: Char?,
            foundUnclosedClass: Boolean,
            opts: GlobOptions,
        ): Parser = Parser(
            glob = glob,
            alternatesStackCtorArg = alternatesStack,
            branchesCtorArg = branches,
            charsCtorArg = chars,
            prev = prev,
            cur = cur,
            foundUnclosedClass = foundUnclosedClass,
            opts = opts,
        )
    }
}
