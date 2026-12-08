package io.github.kotlinmania.globset

import io.github.kotlinmania.ahocorasick.ahocorasick.AhoCorasick
import io.github.kotlinmania.bstr.B
import io.github.kotlinmania.globset.fnv.HashMap
import io.github.kotlinmania.globset.glob.Glob
import io.github.kotlinmania.globset.glob.MatchStrategy
import io.github.kotlinmania.globset.pathutil.fileName
import io.github.kotlinmania.globset.pathutil.fileNameExt
import io.github.kotlinmania.globset.pathutil.normalizePath
import io.github.kotlinmania.regexautomata.Input
import io.github.kotlinmania.regexautomata.PatternSet
import io.github.kotlinmania.regexautomata.meta.Regex
import io.github.kotlinmania.regexautomata.util.pool.Pool
import io.github.kotlinmania.regexautomata.util.pool.PoolGuard
import io.github.kotlinmania.rustlang.alloc.alloc.Global
import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
import io.github.kotlinmania.rustlang.alloc.vec.Vec
import io.github.kotlinmania.rustlang.alloc.vec.new
import io.github.kotlinmania.rustlang.alloc.vec.withCapacity
import io.github.kotlinmania.rustlang.core.clone.clone
import io.github.kotlinmania.rustlang.core.fmt.DebugStruct
import io.github.kotlinmania.rustlang.core.fmt.fmt
import io.github.kotlinmania.rustlang.core.mem.get
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.slice.getMut
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.rustlang.core.str.len
import io.github.kotlinmania.rustlang.std.path.Path

/**
 * Represents an error that can occur when parsing a glob pattern.
 */
public open class Error(
    /**
     * The original glob provided by the caller.
     */
    internal var glob: RustAllocString?,
    /**
     * The kind of error.
     */
    internal var kind: ErrorKind,
) : io.github.kotlinmania.rustlang.core.error.Error {
    public open fun clone(): Error = Error(glob, kind)

    public open fun description(): String = this.kind.description()

    /**
     * Return the glob that caused this error, if one exists.
     */
    public open fun glob(): String? = this.glob?.let({ s -> s }).asStr()

    /**
     * Return the kind of this error.
     */
    public open fun kind(): ErrorKind = this.kind

    public open fun fmt(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> =
        when (val matchVal = this.glob) {
            null -> this.kind.fmt(f)
            else -> {
                val glob = matchVal
                run { f.append("error parsing glob '$glob': ${this.kind}"); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
            }
        }

    public companion object
}

/**
 * GlobSet represents a group of globs that can be matched together in a
 * single pass.
 */
public open class GlobSet internal constructor(
    internal var len: Int,
    stratsCtorArg: Vec<GlobSetMatchStrategy, Global>,
) {
    public var strats: Vec<GlobSetMatchStrategy, Global> = stratsCtorArg
        internal set

    public open fun clone(): GlobSet = GlobSet(len, strats)

    /**
     * Returns true if this set is empty, and therefore matches nothing.
     */
    public open fun isEmpty(): Boolean = this.len == 0

    /**
     * Returns the number of globs in this set.
     */
    public open fun len(): Int = this.len

    /**
     * Returns true if any glob in this set matches the path given.
     */
    public open fun isMatch(path: Path): Boolean = this.isMatchCandidate(Candidate.new(path))

    /**
     * Returns true if any glob in this set matches the path given.
     *
     * This takes a Candidate as input, which can be used to amortize the
     * cost of preparing a path for matching.
     */
    public open fun isMatchCandidate(path: Candidate): Boolean {
        if (this.isEmpty()) {
            return false
        }
        for (strat in this.strats) {
            if (strat.isMatch(path)) {
                return true
            }
        }
        return false
    }

    /**
     * Returns true if all globs in this set match the path given.
     *
     * This will return true if the set of globs is empty, as in that case all
     * `0` of the globs will match.
     *
     * ```kotlin
     * import glob.Glob
     *
     * var builder = GlobSetBuilder.new()
     * builder.add(Glob.new("src/ *").unwrap())
     * builder.add(Glob.new("** / *.rs").unwrap())
     * val set = builder.build().unwrap()
     * check(set.matchesAll("src/foo.rs"))
     * check(!set.matchesAll("src/bar.c"))
     * check(!set.matchesAll("test.rs"))
     * ```
     */
    public open fun matchesAll(path: Path): Boolean = this.matchesAllCandidate(Candidate.new(path))

    /**
     * Returns ture if all globs in this set match the path given.
     *
     * This takes a Candidate as input, which can be used to amortize the cost
     * of peparing a path for matching.
     *
     * This will return true if the set of globs is empty, as in that case all
     * `0` of the globs will match.
     */
    public open fun matchesAllCandidate(path: Candidate): Boolean {
        for (strat in this.strats) {
            if (!strat.isMatch(path)) {
                return false
            }
        }
        return true
    }

    /**
     * Returns the sequence number of every glob pattern that matches the
     * given path.
     */
    public open fun matches(path: Path): Vec<Int, Global> = this.matchesCandidate(Candidate.new(path))

    /**
     * Returns the sequence number of every glob pattern that matches the
     * given path.
     *
     * This takes a Candidate as input, which can be used to amortize the
     * cost of preparing a path for matching.
     */
    public open fun matchesCandidate(path: Candidate): Vec<Int, Global> {
        val into = Vec.new<Int>()
        if (this.isEmpty()) {
            return into
        }
        this.matchesCandidateInto(path, into)
        return into
    }

    /**
     * Adds the sequence number of every glob pattern that matches the given
     * path to the vec given.
     *
     * `into` is cleared before matching begins, and contains the set of
     * sequence numbers (in ascending order) after matching ends. If no globs
     * were matched, then `into` will be empty.
     */
    public open fun matchesInto(path: Path, into: Vec<Int, Global>) {
        this.matchesCandidateInto(Candidate.new(path), into)
    }

    /**
     * Adds the sequence number of every glob pattern that matches the given
     * path to the vec given.
     *
     * `into` is cleared before matching begins, and contains the set of
     * sequence numbers (in ascending order) after matching ends. If no globs
     * were matched, then `into` will be empty.
     *
     * This takes a Candidate as input, which can be used to amortize the
     * cost of preparing a path for matching.
     */
    public open fun matchesCandidateInto(path: Candidate, into: Vec<Int, Global>) {
        into.clear()
        if (this.isEmpty()) {
            return
        }
        for (strat in this.strats) {
            strat.matchesInto(path, into)
        }
        into.sort()
        into.dedup()
    }

    public companion object {
        public operator fun invoke(
            len: Int,
            strats: Vec<GlobSetMatchStrategy, Global>,
        ): GlobSet = GlobSet(
            len = len,
            stratsCtorArg = strats,
        )

        /**
         * Create a new [GlobSetBuilder]. A `GlobSetBuilder` can be used to add
         * new patterns. Once all patterns have been added, `build` should be
         * called to produce a `GlobSet`, which can then be used for matching.
         */
        public fun builder(): GlobSetBuilder = GlobSetBuilder.new()

        /**
         * Create an empty `GlobSet`. An empty set matches nothing.
         */
        public fun empty(): GlobSet = GlobSet(len = 0, strats = Vec.new<GlobSetMatchStrategy>())

        /**
         * Builds a new matcher from a collection of Glob patterns.
         *
         * Once a matcher is built, no new patterns can be added to it.
         */
        public fun <I> new(globs: I): Result<GlobSet, Error> where I : Iterable<Glob> {
            val it = globs.iterator().peekable()
            if (it.peek() == null) {
                return Result.Ok<GlobSet, Error>(GlobSet.empty())
            }
            var len = 0
            val lits = LiteralStrategy.new()
            val baseLits = BasenameLiteralStrategy.new()
            val exts = ExtensionStrategy.new()
            val prefixes = MultiStrategyBuilder.new()
            val suffixes = MultiStrategyBuilder.new()
            val requiredExts = RequiredExtensionStrategyBuilder.new()
            val regexes = MultiStrategyBuilder.new()
            for ((i, p) in it.mapIndexed { index, item -> Pair(index, item) }) {
                len += 1
                val p1 = p.asRef()
                when (val matchVal = MatchStrategy.new(p1)) {
                    is MatchStrategy.Literal -> {
                        val (lit) = matchVal
                        lits.add(i, lit)
                    }
                    is MatchStrategy.BasenameLiteral -> {
                        val (lit1) = matchVal
                        baseLits.add(i, lit1)
                    }
                    is MatchStrategy.Extension -> {
                        val (ext) = matchVal
                        exts.add(i, ext)
                    }
                    is MatchStrategy.Prefix -> {
                        val (prefix) = matchVal
                        prefixes.add(i, prefix)
                    }
                    is MatchStrategy.Suffix -> {
                        val suffix = matchVal.suffix
                        val component = matchVal.component
                        if (component) {
                            lits.add(i, suffix[1 until suffix.size].toString())
                        }
                        suffixes.add(i, suffix)
                    }
                    is MatchStrategy.RequiredExtension -> {
                        val (ext1) = matchVal
                        requiredExts.add(i, ext1, p1.regex().toOwned())
                    }
                    MatchStrategy.Regex -> {
                        regexes.add(i, p1.regex().toOwned())
                    }
                }
            }
            val strats = Vec.withCapacity<GlobSetMatchStrategy>(7)
            // Only add strategies that are populated
            if (!exts.value.isEmpty()) {
                strats.push(GlobSetMatchStrategy.Extension(exts))
            }
            if (!baseLits.value.isEmpty()) {
                strats.push(GlobSetMatchStrategy.BasenameLiteral(baseLits))
            }
            if (!lits.value.isEmpty()) {
                strats.push(GlobSetMatchStrategy.Literal(lits))
            }
            if (!suffixes.isEmpty()) {
                strats.push(GlobSetMatchStrategy.Suffix(suffixes.suffix()))
            }
            if (!prefixes.isEmpty()) {
                strats.push(GlobSetMatchStrategy.Prefix(prefixes.prefix()))
            }
            if (!requiredExts.value.isEmpty()) {
                strats.push(GlobSetMatchStrategy.RequiredExtension(when (val tryResult = requiredExts.build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<GlobSet, Error>(tryResult.errValue()) }))
            }
            if (!regexes.isEmpty()) {
                strats.push(GlobSetMatchStrategy.Regex(when (val tryResult = regexes.regexSet()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<GlobSet, Error>(tryResult.errValue()) }))
            }
            return Result.Ok<GlobSet, Error>(GlobSet(len = len, strats = strats))
        }

        /**
         * Create a default empty GlobSet.
         */
        public fun default(): GlobSet = GlobSet.empty()
    }
}

/**
 * GlobSetBuilder builds a group of patterns that can be used to
 * simultaneously match a file path.
 */
public open class GlobSetBuilder internal constructor(
    patsCtorArg: Vec<Glob, Global>,
) {
    public var pats: Vec<Glob, Global> = patsCtorArg
        internal set

    public open fun clone(): GlobSetBuilder = GlobSetBuilder(pats)

    /**
     * Builds a new matcher from all of the glob patterns added so far.
     *
     * Once a matcher is built, no new patterns can be added to it.
     */
    public open fun build(): Result<GlobSet, Error> = GlobSet.new(ArrayDeque(this.pats.asSlice()))

    /**
     * Add a new pattern to this set.
     */
    public open fun add(pat: Glob): GlobSetBuilder {
        this.pats.push(pat)
        return this
    }

    public companion object {
        public operator fun invoke(
            pats: Vec<Glob, Global>,
        ): GlobSetBuilder = GlobSetBuilder(
            patsCtorArg = pats,
        )

        /**
         * Create a new `GlobSetBuilder`. A `GlobSetBuilder` can be used to add new
         * patterns. Once all patterns have been added, `build` should be called
         * to produce a [GlobSet], which can then be used for matching.
         */
        public fun new(): GlobSetBuilder = GlobSetBuilder(pats = Vec.new<Glob>())
    }
}

/**
 * A candidate path for matching.
 *
 * All glob matching in this crate operates on `Candidate` values.
 * Constructing candidates has a very small cost associated with it, so
 * callers may find it beneficial to amortize that cost when matching a single
 * path against multiple globs or sets of globs.
 */
public open class Candidate(
    public var path: List<UByte>,
    public var basename: List<UByte>,
    public var ext: List<UByte>,
) {
    public open fun clone(): Candidate = Candidate(path, basename, ext)

    public open fun fmt(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> = run { DebugStruct(f, "Candidate").field("path", this.path.asBstr()).field("basename", this.basename.asBstr()).field("ext", this.ext.asBstr()).finish(); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }

    public open fun pathPrefix(max: Int): List<UByte> =
        if (this.path.size <= max) {
            this.path
        } else {
            ((this.path).subList(0, max))
        }

    public open fun pathSuffix(max: Int): List<UByte> =
        if (this.path.size <= max) {
            this.path
        } else {
            ((this.path).subList(this.path.size - max, (this.path).size))
        }

    public companion object {
        /**
         * Create a new candidate for matching from the given path.
         */
        public fun new(path: Path): Candidate = Candidate.fromCow(Vec.fromPathLossy(path))

        /**
         * Create a new candidate for matching from the given path as a sequence
         * of bytes.
         *
         * Generally speaking, this routine expects the bytes to be
         * _conventionally_ UTF-8. It is legal for the byte sequence to contain
         * invalid UTF-8. However, if the bytes are in some other encoding that
         * isn't ASCII compatible (for example, UTF-16), then the results of
         * matching are unspecified.
         */
        public fun fromBytes(path: List<UByte>): Candidate = Candidate.fromCow(path)

        public fun fromCow(path: List<UByte>): Candidate {
            val path1 = normalizePath(path)
            val basename = run { val optRecv0 = fileName(path1); val optDefault0 = B(""); optRecv0 ?: optDefault0 }
            val ext = run { val optRecv1 = fileNameExt(basename); val optDefault1 = B(""); optRecv1 ?: optDefault1 }
            return Candidate(path = path1, basename = basename, ext = ext)
        }
    }
}

public open class LiteralStrategy internal constructor(
    valueCtorArg: HashMap<Vec<UByte, Global>, Vec<Int, Global>>,
) {
    public var value: HashMap<Vec<UByte, Global>, Vec<Int, Global>> = valueCtorArg
        internal set

    public var field0: HashMap<Vec<UByte, Global>, Vec<Int, Global>>
        get() = value
        set(v) {
            value = v
        }

    public open fun clone(): LiteralStrategy = LiteralStrategy(value)

    public open fun add(globalIndex: Int, lit: RustAllocString) {
        this.value.entry(lit.intoBytes()).orInsert(Vec.new()).push(globalIndex)
    }

    public open fun isMatch(candidate: Candidate): Boolean = this.value.containsKey(candidate.path.asBytes())

    public open fun matchesInto(candidate: Candidate, matches: Vec<Int, Global>) {
        when (val matchVal = this.value.get(candidate.path.asBytes())) {
            null -> {}
            else -> {
                val hits = matchVal
                matches.extend(hits)
            }
        }
    }

    public companion object {
        public operator fun invoke(
            value: HashMap<Vec<UByte, Global>, Vec<Int, Global>>,
        ): LiteralStrategy = LiteralStrategy(
            valueCtorArg = value,
        )

        public fun new(): LiteralStrategy = LiteralStrategy(HashMap.default())
    }
}

public open class BasenameLiteralStrategy internal constructor(
    valueCtorArg: HashMap<Vec<UByte, Global>, Vec<Int, Global>>,
) {
    public var value: HashMap<Vec<UByte, Global>, Vec<Int, Global>> = valueCtorArg
        internal set

    public var field0: HashMap<Vec<UByte, Global>, Vec<Int, Global>>
        get() = value
        set(v) {
            value = v
        }

    public open fun clone(): BasenameLiteralStrategy = BasenameLiteralStrategy(value)

    public open fun add(globalIndex: Int, lit: RustAllocString) {
        this.value.entry(lit.intoBytes()).orInsert(Vec.new()).push(globalIndex)
    }

    public open fun isMatch(candidate: Candidate): Boolean {
        if (candidate.basename.isEmpty()) {
            return false
        }
        return this.value.containsKey(candidate.basename.asBytes())
    }

    public open fun matchesInto(candidate: Candidate, matches: Vec<Int, Global>) {
        if (candidate.basename.isEmpty()) {
            return
        }
        when (val matchVal = this.value.get(candidate.basename.asBytes())) {
            null -> {}
            else -> {
                val hits = matchVal
                matches.extend(hits)
            }
        }
    }

    public companion object {
        public operator fun invoke(
            value: HashMap<Vec<UByte, Global>, Vec<Int, Global>>,
        ): BasenameLiteralStrategy = BasenameLiteralStrategy(
            valueCtorArg = value,
        )

        public fun new(): BasenameLiteralStrategy = BasenameLiteralStrategy(HashMap.default())
    }
}

public open class ExtensionStrategy internal constructor(
    valueCtorArg: HashMap<Vec<UByte, Global>, Vec<Int, Global>>,
) {
    public var value: HashMap<Vec<UByte, Global>, Vec<Int, Global>> = valueCtorArg
        internal set

    public var field0: HashMap<Vec<UByte, Global>, Vec<Int, Global>>
        get() = value
        set(v) {
            value = v
        }

    public open fun clone(): ExtensionStrategy = ExtensionStrategy(value)

    public open fun add(globalIndex: Int, ext: RustAllocString) {
        this.value.entry(ext.intoBytes()).orInsert(Vec.new()).push(globalIndex)
    }

    public open fun isMatch(candidate: Candidate): Boolean {
        if (candidate.ext.isEmpty()) {
            return false
        }
        return this.value.containsKey(candidate.ext.asBytes())
    }

    public open fun matchesInto(candidate: Candidate, matches: Vec<Int, Global>) {
        if (candidate.ext.isEmpty()) {
            return
        }
        when (val matchVal = this.value.get(candidate.ext.asBytes())) {
            null -> {}
            else -> {
                val hits = matchVal
                matches.extend(hits)
            }
        }
    }

    public companion object {
        public operator fun invoke(
            value: HashMap<Vec<UByte, Global>, Vec<Int, Global>>,
        ): ExtensionStrategy = ExtensionStrategy(
            valueCtorArg = value,
        )

        public fun new(): ExtensionStrategy = ExtensionStrategy(HashMap.default())
    }
}

public open class PrefixStrategy internal constructor(
    public var matcher: AhoCorasick,
    mapCtorArg: Vec<Int, Global>,
    public var longest: Int,
) {
    public var map: Vec<Int, Global> = mapCtorArg
        internal set

    public open fun clone(): PrefixStrategy = PrefixStrategy(matcher, map, longest)

    public open fun isMatch(candidate: Candidate): Boolean {
        val path = candidate.pathPrefix(this.longest)
        for (m in this.matcher.findOverlappingIter(path)) {
            if (m.start() == 0) {
                return true
            }
        }
        return false
    }

    public open fun matchesInto(candidate: Candidate, matches: Vec<Int, Global>) {
        val path = candidate.pathPrefix(this.longest)
        for (m in this.matcher.findOverlappingIter(path)) {
            if (m.start() == 0) {
                matches.push(this.map.get(m.pattern()))
            }
        }
    }

    public companion object {
        public operator fun invoke(
            matcher: AhoCorasick,
            map: Vec<Int, Global>,
            longest: Int,
        ): PrefixStrategy = PrefixStrategy(
            matcher = matcher,
            mapCtorArg = map,
            longest = longest,
        )
    }
}

public open class SuffixStrategy internal constructor(
    public var matcher: AhoCorasick,
    mapCtorArg: Vec<Int, Global>,
    public var longest: Int,
) {
    public var map: Vec<Int, Global> = mapCtorArg
        internal set

    public open fun clone(): SuffixStrategy = SuffixStrategy(matcher, map, longest)

    public open fun isMatch(candidate: Candidate): Boolean {
        val path = candidate.pathSuffix(this.longest)
        for (m in this.matcher.findOverlappingIter(path)) {
            if (m.end() == path.size) {
                return true
            }
        }
        return false
    }

    public open fun matchesInto(candidate: Candidate, matches: Vec<Int, Global>) {
        val path = candidate.pathSuffix(this.longest)
        for (m in this.matcher.findOverlappingIter(path)) {
            if (m.end() == path.size) {
                matches.push(this.map.get(m.pattern()))
            }
        }
    }

    public companion object {
        public operator fun invoke(
            matcher: AhoCorasick,
            map: Vec<Int, Global>,
            longest: Int,
        ): SuffixStrategy = SuffixStrategy(
            matcher = matcher,
            mapCtorArg = map,
            longest = longest,
        )
    }
}

public open class RequiredExtensionStrategy internal constructor(
    valueCtorArg: HashMap<Vec<UByte, Global>, Vec<Pair<Int, Regex>, Global>>,
) {
    public var value: HashMap<Vec<UByte, Global>, Vec<Pair<Int, Regex>, Global>> = valueCtorArg
        internal set

    public var field0: HashMap<Vec<UByte, Global>, Vec<Pair<Int, Regex>, Global>>
        get() = value
        set(v) {
            value = v
        }

    public open fun clone(): RequiredExtensionStrategy = RequiredExtensionStrategy(value)

    public open fun isMatch(candidate: Candidate): Boolean {
        if (candidate.ext.isEmpty()) {
            return false
        }
        return when (val matchVal = this.value.get(candidate.ext.asBytes())) {
            null -> false
            else -> {
                val regexes = matchVal
                for ((_, re) in regexes) {
                    if (re.isMatch(candidate.path.asBytes())) {
                        return true
                    }
                }
                false
            }
        }
    }

    public open fun matchesInto(candidate: Candidate, matches: Vec<Int, Global>) {
        if (candidate.ext.isEmpty()) {
            return
        }
        when (val matchVal = this.value.get(candidate.ext.asBytes())) {
            null -> {}
            else -> {
                val regexes = matchVal
                for ((globalIndex, re) in regexes) {
                    if (re.isMatch(candidate.path.asBytes())) {
                        matches.push(globalIndex)
                    }
                }
            }
        }
    }

    public companion object {
        public operator fun invoke(
            value: HashMap<Vec<UByte, Global>, Vec<Pair<Int, Regex>, Global>>,
        ): RequiredExtensionStrategy = RequiredExtensionStrategy(
            valueCtorArg = value,
        )
    }
}

public open class RegexSetStrategy internal constructor(
    public var matcher: Regex,
    mapCtorArg: Vec<Int, Global>,
    patsetCtorArg: Pool<PatternSet, PatternSetPoolFn>,
) {
    public var map: Vec<Int, Global> = mapCtorArg
        internal set

    // We use a pool of PatternSets to hopefully allocating a fresh one on each
    // call.
    //
    // Note: In the next semver breaking release, we should drop this pool and
    // expose an opaque type that wraps PatternSet. Then callers can provide
    // it to `matchesInto` directly. Callers might still want to use a pool
    // or similar to amortize allocation, but that matches the status quo and
    // absolves us of needing to do it here.
    public var patset: Pool<PatternSet, PatternSetPoolFn> = patsetCtorArg
        internal set

    public open fun clone(): RegexSetStrategy = RegexSetStrategy(matcher, map, patset)

    public open fun isMatch(candidate: Candidate): Boolean = this.matcher.isMatch(candidate.path.asBytes())

    public open fun matchesInto(candidate: Candidate, matches: Vec<Int, Global>) {
        val input = Input.new(candidate.path.asBytes())
        val patset = this.patset.get()
        patset.clear()
        this.matcher.whichOverlappingMatches(input, patset)
        for (i in patset.iter()) {
            matches.push(this.map.get(i))
        }
        PoolGuard.put(patset)
    }

    public companion object {
        public operator fun invoke(
            matcher: Regex,
            map: Vec<Int, Global>,
            patset: Pool<PatternSet, PatternSetPoolFn>,
        ): RegexSetStrategy = RegexSetStrategy(
            matcher = matcher,
            mapCtorArg = map,
            patsetCtorArg = patset,
        )
    }
}

public open class MultiStrategyBuilder internal constructor(
    literalsCtorArg: Vec<RustAllocString, Global>,
    mapCtorArg: Vec<Int, Global>,
    public var longest: Int,
) {
    public var literals: Vec<RustAllocString, Global> = literalsCtorArg
        internal set

    public var map: Vec<Int, Global> = mapCtorArg
        internal set

    public open fun clone(): MultiStrategyBuilder = MultiStrategyBuilder(literals, map, longest)

    public open fun add(globalIndex: Int, literal: RustAllocString) {
        if (literal.len() > this.longest) {
            this.longest = literal.len()
        }
        this.map.push(globalIndex)
        this.literals.push(literal)
    }

    public open fun prefix(): PrefixStrategy = PrefixStrategy(matcher = AhoCorasick.new(this.literals).unwrap(), map = this.map, longest = this.longest)

    public open fun suffix(): SuffixStrategy = SuffixStrategy(matcher = AhoCorasick.new(this.literals).unwrap(), map = this.map, longest = this.longest)

    public open fun regexSet(): Result<RegexSetStrategy, Error> {
        val matcher = when (val tryResult = newRegexSet(this.literals)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RegexSetStrategy, Error>(tryResult.errValue()) }
        val patternLen = matcher.patternLen()
        val create: PatternSetPoolFn = { PatternSet.new(patternLen) }
        return Result.Ok<RegexSetStrategy, Error>(RegexSetStrategy(matcher = matcher, map = this.map, patset = Pool.new(create)))
    }

    public open fun isEmpty(): Boolean = this.literals.isEmpty()

    public companion object {
        public operator fun invoke(
            literals: Vec<RustAllocString, Global>,
            map: Vec<Int, Global>,
            longest: Int,
        ): MultiStrategyBuilder = MultiStrategyBuilder(
            literalsCtorArg = literals,
            mapCtorArg = map,
            longest = longest,
        )

        public fun new(): MultiStrategyBuilder = MultiStrategyBuilder(literals = Vec.new<RustAllocString>(), map = Vec.new<Int>(), longest = 0)
    }
}

public open class RequiredExtensionStrategyBuilder internal constructor(
    valueCtorArg: HashMap<Vec<UByte, Global>, Vec<Pair<Int, RustAllocString>, Global>>,
) {
    public var value: HashMap<Vec<UByte, Global>, Vec<Pair<Int, RustAllocString>, Global>> = valueCtorArg
        internal set

    public var field0: HashMap<Vec<UByte, Global>, Vec<Pair<Int, RustAllocString>, Global>>
        get() = value
        set(v) {
            value = v
        }

    public open fun clone(): RequiredExtensionStrategyBuilder = RequiredExtensionStrategyBuilder(value)

    public open fun add(globalIndex: Int, ext: RustAllocString, regex: RustAllocString) {
        this.value.entry(ext.intoBytes()).orInsert(Vec.new()).push(Pair(globalIndex, regex))
    }

    public open fun build(): Result<RequiredExtensionStrategy, Error> {
        val exts = HashMap.default()
        for ((ext, regexes) in this.value.intoIter()) {
            exts.insert(ext.clone(), Vec.new())
            for ((globalIndex, regex) in regexes) {
                val compiled = when (val tryResult = newRegex(regex)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RequiredExtensionStrategy, Error>(tryResult.errValue()) }
                exts.getMut(ext)!!.push(Pair(globalIndex, compiled))
            }
        }
        return Result.Ok<RequiredExtensionStrategy, Error>(RequiredExtensionStrategy(exts))
    }

    public companion object {
        public operator fun invoke(
            value: HashMap<Vec<UByte, Global>, Vec<Pair<Int, RustAllocString>, Global>>,
        ): RequiredExtensionStrategyBuilder = RequiredExtensionStrategyBuilder(
            valueCtorArg = value,
        )

        public fun new(): RequiredExtensionStrategyBuilder = RequiredExtensionStrategyBuilder(HashMap.default())
    }
}
