// port-lint: tests glob.rs
package io.github.kotlinmania.globset.glob

import io.github.kotlinmania.globset.Candidate
import io.github.kotlinmania.globset.ErrorKind
import io.github.kotlinmania.globset.GlobSetBuilder
import io.github.kotlinmania.globset.Token.*
import io.github.kotlinmania.regexautomata.meta.Regex
import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
import io.github.kotlinmania.rustlang.alloc.vec.Vec
import io.github.kotlinmania.rustlang.std.path.Path

/**
 * A strategic matcher for a single pattern.
 */
public open class GlobStrategic(
    /**
     * The match strategy to use.
     */
    public var strategy: MatchStrategy,
    /**
     * The pattern, as a compiled regex.
     */
    public var re: Regex,
) {
    public open fun clone(): GlobStrategic = GlobStrategic(strategy, re)

    /**
     * Tests whether the given path matches this pattern or not.
     */
    public open fun isMatch(path: Path): Boolean = this.isMatchCandidate(Candidate.new(path))

    /**
     * Tests whether the given path matches this pattern or not.
     */
    public open fun isMatchCandidate(candidate: Candidate): Boolean {
        val bytePath = candidate.path
        return when (val matchVal = this.strategy) {
            is MatchStrategy.Literal -> {
                val (lit) = matchVal
                lit.asBytes() == bytePath
            }
            is MatchStrategy.BasenameLiteral -> {
                val (lit1) = matchVal
                lit1.asBytes() == candidate.basename
            }
            is MatchStrategy.Extension -> {
                val (ext) = matchVal
                ext.asBytes() == candidate.ext
            }
            is MatchStrategy.Prefix -> {
                val (pre) = matchVal
                startsWith(pre.asBytes(), bytePath)
            }
            is MatchStrategy.Suffix -> {
                val suffix = matchVal.suffix
                val component = matchVal.component
                if (component && bytePath == ((suffix.encodeToByteArray().map { it.toUByte() }).subList(1, (suffix.encodeToByteArray().map { it.toUByte() }).size))) {
                    return true
                }
                endsWith(suffix.encodeToByteArray().map { it.toUByte() }, bytePath)
            }
            is MatchStrategy.RequiredExtension -> {
                val (ext1) = matchVal
                val ext2 = ext1.asBytes()
                candidate.ext == ext2 && this.re.isMatch(bytePath)
            }
            MatchStrategy.Regex -> this.re.isMatch(bytePath)
        }
    }

    public companion object
}

public open class Options(
    public var casei: Boolean?,
    public var litsep: Boolean?,
    public var bsesc: Boolean?,
    public var ealtre: Boolean?,
    public var unccls: Boolean?,
) {
    public open fun clone(): Options = Options(casei, litsep, bsesc, ealtre, unccls)

    public companion object {
        public fun default(): Options = Options(null, null, null, null, null)
    }
}

internal fun s(string: String): RustAllocString = RustAllocString.from(string)

internal fun cls(s: Char, e: Char): Token = Class(negated = false, ranges = Vec.from(listOf(Pair(s, e))))

internal fun classn(s: Char, e: Char): Token = Class(negated = true, ranges = Vec.from(listOf(Pair(s, e))))

internal fun rclass(ranges: List<Pair<Char, Char>>): Token = Class(negated = false, ranges = Vec.from(ranges))

internal fun rclassn(ranges: List<Pair<Char, Char>>): Token = Class(negated = true, ranges = Vec.from(ranges))

public val CASEI: Options = Options(casei = true, litsep = null, bsesc = null, ealtre = null, unccls = null)

public val SLASHLIT: Options = Options(casei = null, litsep = true, bsesc = null, ealtre = null, unccls = null)

public val NOBSESC: Options = Options(casei = null, litsep = null, bsesc = false, ealtre = null, unccls = null)

public val BSESC: Options = Options(casei = null, litsep = null, bsesc = true, ealtre = null, unccls = null)

public val EALTRE: Options = Options(casei = null, litsep = null, bsesc = true, ealtre = true, unccls = null)

public val UNCCLS: Options = Options(casei = null, litsep = null, bsesc = null, ealtre = null, unccls = true)

public class GlobInlineTests {
    @kotlin.test.Test
    public fun literal1() {
        val pat = Glob.new("a").unwrap()
        check(Vec.from(listOf(Literal('a'))) == pat.tokens.value)
    }

    @kotlin.test.Test
    public fun literal2() {
        val pat = Glob.new("ab").unwrap()
        check(Vec.from(listOf(Literal('a'), Literal('b'))) == pat.tokens.value)
    }

    @kotlin.test.Test
    public fun any1() {
        val pat = Glob.new("?").unwrap()
        check(Vec.from(listOf(Any)) == pat.tokens.value)
    }

    @kotlin.test.Test
    public fun any2() {
        val pat = Glob.new("a?b").unwrap()
        check(Vec.from(listOf(Literal('a'), Any, Literal('b'))) == pat.tokens.value)
    }

    @kotlin.test.Test
    public fun seq1() {
        val pat = Glob.new("*").unwrap()
        check(Vec.from(listOf(ZeroOrMore)) == pat.tokens.value)
    }

    @kotlin.test.Test
    public fun seq2() {
        val pat = Glob.new("a*b").unwrap()
        check(Vec.from(listOf(Literal('a'), ZeroOrMore, Literal('b'))) == pat.tokens.value)
    }

    @kotlin.test.Test
    public fun seq3() {
        val pat = Glob.new("*a*b*").unwrap()
        check(Vec.from(listOf(ZeroOrMore, Literal('a'), ZeroOrMore, Literal('b'), ZeroOrMore)) == pat.tokens.value)
    }

    @kotlin.test.Test
    public fun rseq1() {
        val pat = Glob.new("**").unwrap()
        check(Vec.from(listOf(RecursivePrefix)) == pat.tokens.value)
    }

    @kotlin.test.Test
    public fun rseq2() {
        val pat = Glob.new("**/").unwrap()
        check(Vec.from(listOf(RecursivePrefix)) == pat.tokens.value)
    }

    @kotlin.test.Test
    public fun rseq3() {
        val pat = Glob.new("/**").unwrap()
        check(Vec.from(listOf(RecursiveSuffix)) == pat.tokens.value)
    }

    @kotlin.test.Test
    public fun rseq4() {
        val pat = Glob.new("/**/").unwrap()
        check(Vec.from(listOf(RecursiveZeroOrMore)) == pat.tokens.value)
    }

    @kotlin.test.Test
    public fun rseq5() {
        val pat = Glob.new("a/**/b").unwrap()
        check(Vec.from(listOf(Literal('a'), RecursiveZeroOrMore, Literal('b'))) == pat.tokens.value)
    }

    @kotlin.test.Test
    public fun cls1() {
        val pat = Glob.new("[a]").unwrap()
        check(Vec.from(listOf(cls('a', 'a'))) == pat.tokens.value)
    }

    @kotlin.test.Test
    public fun cls2() {
        val pat = Glob.new("[!a]").unwrap()
        check(Vec.from(listOf(classn('a', 'a'))) == pat.tokens.value)
    }

    @kotlin.test.Test
    public fun cls3() {
        val pat = Glob.new("[a-z]").unwrap()
        check(Vec.from(listOf(cls('a', 'z'))) == pat.tokens.value)
    }

    @kotlin.test.Test
    public fun cls4() {
        val pat = Glob.new("[!a-z]").unwrap()
        check(Vec.from(listOf(classn('a', 'z'))) == pat.tokens.value)
    }

    @kotlin.test.Test
    public fun cls5() {
        val pat = Glob.new("[-]").unwrap()
        check(Vec.from(listOf(cls('-', '-'))) == pat.tokens.value)
    }

    @kotlin.test.Test
    public fun cls6() {
        val pat = Glob.new("[]]").unwrap()
        check(Vec.from(listOf(cls(']', ']'))) == pat.tokens.value)
    }

    @kotlin.test.Test
    public fun cls7() {
        val pat = Glob.new("[*]").unwrap()
        check(Vec.from(listOf(cls('*', '*'))) == pat.tokens.value)
    }

    @kotlin.test.Test
    public fun cls8() {
        val pat = Glob.new("[!!]").unwrap()
        check(Vec.from(listOf(classn('!', '!'))) == pat.tokens.value)
    }

    @kotlin.test.Test
    public fun cls9() {
        val pat = Glob.new("[a-]").unwrap()
        check(Vec.from(listOf(rclass(listOf(Pair('a', 'a'), Pair('-', '-'))))) == pat.tokens.value)
    }

    @kotlin.test.Test
    public fun cls10() {
        val pat = Glob.new("[-a-z]").unwrap()
        check(Vec.from(listOf(rclass(listOf(Pair('-', '-'), Pair('a', 'z'))))) == pat.tokens.value)
    }

    @kotlin.test.Test
    public fun cls11() {
        val pat = Glob.new("[a-z-]").unwrap()
        check(Vec.from(listOf(rclass(listOf(Pair('a', 'z'), Pair('-', '-'))))) == pat.tokens.value)
    }

    @kotlin.test.Test
    public fun cls12() {
        val pat = Glob.new("[-a-z-]").unwrap()
        check(Vec.from(listOf(rclass(listOf(Pair('-', '-'), Pair('a', 'z'), Pair('-', '-'))))) == pat.tokens.value)
    }

    @kotlin.test.Test
    public fun cls13() {
        val pat = Glob.new("[]-z]").unwrap()
        check(Vec.from(listOf(cls(']', 'z'))) == pat.tokens.value)
    }

    @kotlin.test.Test
    public fun cls14() {
        val pat = Glob.new("[--z]").unwrap()
        check(Vec.from(listOf(cls('-', 'z'))) == pat.tokens.value)
    }

    @kotlin.test.Test
    public fun cls15() {
        val pat = Glob.new("[ --]").unwrap()
        check(Vec.from(listOf(cls(' ', '-'))) == pat.tokens.value)
    }

    @kotlin.test.Test
    public fun cls16() {
        val pat = Glob.new("[0-9a-z]").unwrap()
        check(Vec.from(listOf(rclass(listOf(Pair('0', '9'), Pair('a', 'z'))))) == pat.tokens.value)
    }

    @kotlin.test.Test
    public fun cls17() {
        val pat = Glob.new("[a-z0-9]").unwrap()
        check(Vec.from(listOf(rclass(listOf(Pair('a', 'z'), Pair('0', '9'))))) == pat.tokens.value)
    }

    @kotlin.test.Test
    public fun cls18() {
        val pat = Glob.new("[!0-9a-z]").unwrap()
        check(Vec.from(listOf(rclassn(listOf(Pair('0', '9'), Pair('a', 'z'))))) == pat.tokens.value)
    }

    @kotlin.test.Test
    public fun cls19() {
        val pat = Glob.new("[!a-z0-9]").unwrap()
        check(Vec.from(listOf(rclassn(listOf(Pair('a', 'z'), Pair('0', '9'))))) == pat.tokens.value)
    }

    @kotlin.test.Test
    public fun cls20() {
        val pat = Glob.new("[^a]").unwrap()
        check(Vec.from(listOf(classn('a', 'a'))) == pat.tokens.value)
    }

    @kotlin.test.Test
    public fun cls21() {
        val pat = Glob.new("[^a-z]").unwrap()
        check(Vec.from(listOf(classn('a', 'z'))) == pat.tokens.value)
    }

    @kotlin.test.Test
    public fun errUnclosed1() {
        val err = Glob.new("[").unwrapErr()
        check(ErrorKind.UnclosedClass == err.kind())
    }

    @kotlin.test.Test
    public fun errUnclosed2() {
        val err = Glob.new("[]").unwrapErr()
        check(ErrorKind.UnclosedClass == err.kind())
    }

    @kotlin.test.Test
    public fun errUnclosed3() {
        val err = Glob.new("[!").unwrapErr()
        check(ErrorKind.UnclosedClass == err.kind())
    }

    @kotlin.test.Test
    public fun errUnclosed4() {
        val err = Glob.new("[!]").unwrapErr()
        check(ErrorKind.UnclosedClass == err.kind())
    }

    @kotlin.test.Test
    public fun errRange1() {
        val err = Glob.new("[z-a]").unwrapErr()
        check(ErrorKind.InvalidRange('z', 'a') == err.kind())
    }

    @kotlin.test.Test
    public fun errRange2() {
        val err = Glob.new("[z--]").unwrapErr()
        check(ErrorKind.InvalidRange('z', '-') == err.kind())
    }

    @kotlin.test.Test
    public fun errAlt1() {
        val err = Glob.new("{a,b").unwrapErr()
        check(ErrorKind.UnclosedAlternates == err.kind())
    }

    @kotlin.test.Test
    public fun errAlt2() {
        val err = Glob.new("{a,{b,c}").unwrapErr()
        check(ErrorKind.UnclosedAlternates == err.kind())
    }

    @kotlin.test.Test
    public fun errAlt3() {
        val err = Glob.new("a,b}").unwrapErr()
        check(ErrorKind.UnopenedAlternates == err.kind())
    }

    @kotlin.test.Test
    public fun errAlt4() {
        val err = Glob.new("{a,b}}").unwrapErr()
        check(ErrorKind.UnopenedAlternates == err.kind())
    }

    @kotlin.test.Test
    public fun allowUnclosedClassSingle() {
        val builder = GlobBuilder.new("[")
        when (val matchVal = UNCCLS.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = UNCCLS.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = UNCCLS.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = UNCCLS.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = UNCCLS.unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^\\[\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun allowUnclosedClassMany() {
        val builder = GlobBuilder.new("[abc")
        when (val matchVal = UNCCLS.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = UNCCLS.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = UNCCLS.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = UNCCLS.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = UNCCLS.unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^\\[abc\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun allowUnclosedClassEmpty1() {
        val builder = GlobBuilder.new("[]")
        when (val matchVal = UNCCLS.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = UNCCLS.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = UNCCLS.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = UNCCLS.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = UNCCLS.unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^\\[\\]\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun allowUnclosedClassEmpty2() {
        val builder = GlobBuilder.new("[][")
        when (val matchVal = UNCCLS.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = UNCCLS.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = UNCCLS.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = UNCCLS.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = UNCCLS.unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^\\[\\]\\[\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun allowUnclosedClassNegatedUnclosed() {
        val builder = GlobBuilder.new("[!")
        when (val matchVal = UNCCLS.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = UNCCLS.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = UNCCLS.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = UNCCLS.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = UNCCLS.unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^\\[!\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun allowUnclosedClassNegatedEmpty() {
        val builder = GlobBuilder.new("[!]")
        when (val matchVal = UNCCLS.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = UNCCLS.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = UNCCLS.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = UNCCLS.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = UNCCLS.unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^\\[!\\]\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun allowUnclosedClassBrace1() {
        val builder = GlobBuilder.new("{[abc,xyz}")
        when (val matchVal = UNCCLS.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = UNCCLS.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = UNCCLS.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = UNCCLS.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = UNCCLS.unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^(?:\\[abc|xyz)\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun allowUnclosedClassBrace2() {
        val builder = GlobBuilder.new("{[abc,[xyz}")
        when (val matchVal = UNCCLS.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = UNCCLS.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = UNCCLS.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = UNCCLS.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = UNCCLS.unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^(?:\\[abc|\\[xyz)\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun allowUnclosedClassBrace3() {
        val builder = GlobBuilder.new("{[abc],[xyz}")
        when (val matchVal = UNCCLS.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = UNCCLS.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = UNCCLS.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = UNCCLS.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = UNCCLS.unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^(?:[abc]|\\[xyz)\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun reEmpty() {
        val builder = GlobBuilder.new("")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun reCasei() {
        val builder = GlobBuilder.new("a")
        when (val matchVal = CASEI.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = CASEI.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = CASEI.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = CASEI.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = CASEI.unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "(?i)^a\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun reSlash1() {
        val builder = GlobBuilder.new("?")
        when (val matchVal = SLASHLIT.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = SLASHLIT.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = SLASHLIT.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = SLASHLIT.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = SLASHLIT.unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^[^/]\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun reSlash2() {
        val builder = GlobBuilder.new("*")
        when (val matchVal = SLASHLIT.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = SLASHLIT.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = SLASHLIT.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = SLASHLIT.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = SLASHLIT.unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^[^/]*\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re1() {
        val builder = GlobBuilder.new("a")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^a\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re2() {
        val builder = GlobBuilder.new("?")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^.\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re3() {
        val builder = GlobBuilder.new("*")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^.*\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re4() {
        val builder = GlobBuilder.new("a?")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^a.\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re5() {
        val builder = GlobBuilder.new("?a")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^.a\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re6() {
        val builder = GlobBuilder.new("a*")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^a.*\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re7() {
        val builder = GlobBuilder.new("*a")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^.*a\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re8() {
        val builder = GlobBuilder.new("[*]")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^[\\*]\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re9() {
        val builder = GlobBuilder.new("[+]")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^[\\+]\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re10() {
        val builder = GlobBuilder.new("+")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^\\+\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re11() {
        val builder = GlobBuilder.new("☃")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^\\xe2\\x98\\x83\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re12() {
        val builder = GlobBuilder.new("**")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^.*\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re13() {
        val builder = GlobBuilder.new("**/")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^.*\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re14() {
        val builder = GlobBuilder.new("**/*")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^(?:/?|.*/).*\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re15() {
        val builder = GlobBuilder.new("**/**")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^.*\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re16() {
        val builder = GlobBuilder.new("**/**/*")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^(?:/?|.*/).*\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re17() {
        val builder = GlobBuilder.new("**/**/**")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^.*\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re18() {
        val builder = GlobBuilder.new("**/**/**/*")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^(?:/?|.*/).*\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re19() {
        val builder = GlobBuilder.new("a/**")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^a/.*\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re20() {
        val builder = GlobBuilder.new("a/**/**")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^a/.*\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re21() {
        val builder = GlobBuilder.new("a/**/**/**")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^a/.*\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re22() {
        val builder = GlobBuilder.new("a/**/b")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^a(?:/|/.*/)b\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re23() {
        val builder = GlobBuilder.new("a/**/**/b")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^a(?:/|/.*/)b\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re24() {
        val builder = GlobBuilder.new("a/**/**/**/b")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^a(?:/|/.*/)b\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re25() {
        val builder = GlobBuilder.new("**/b")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^(?:/?|.*/)b\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re26() {
        val builder = GlobBuilder.new("**/**/b")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^(?:/?|.*/)b\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re27() {
        val builder = GlobBuilder.new("**/**/**/b")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^(?:/?|.*/)b\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re28() {
        val builder = GlobBuilder.new("a**")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^a.*.*\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re29() {
        val builder = GlobBuilder.new("**a")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^.*.*a\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re30() {
        val builder = GlobBuilder.new("a**b")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^a.*.*b\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re31() {
        val builder = GlobBuilder.new("***")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^.*.*.*\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re32() {
        val builder = GlobBuilder.new("/a**")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^/a.*.*\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re33() {
        val builder = GlobBuilder.new("/**a")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^/.*.*a\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re34() {
        val builder = GlobBuilder.new("/a**b")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^/a.*.*b\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re35() {
        val builder = GlobBuilder.new("{a,b}")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^(?:a|b)\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re36() {
        val builder = GlobBuilder.new("{a,{b,c}}")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^(?:a|(?:b|c))\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun re37() {
        val builder = GlobBuilder.new("{{a,b},{c,d}}")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        when (val matchVal4 = Options.default().unccls) {
            null -> {}
            else -> {
                val unccls = matchVal4
                builder.allowUnclosedClass(unccls)
            }
        }
        val pat = builder.build().unwrap()
        check(RustAllocString.from("(?-u)" + "^(?:(?:a|b)|(?:c|d))\$") == pat.regex())
    }

    @kotlin.test.Test
    public fun match1() {
        val builder = GlobBuilder.new("a")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("a"))
        check(strategic.isMatch("a"))
        check(set.isMatch("a"))
    }

    @kotlin.test.Test
    public fun match2() {
        val builder = GlobBuilder.new("a*b")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("a_b"))
        check(strategic.isMatch("a_b"))
        check(set.isMatch("a_b"))
    }

    @kotlin.test.Test
    public fun match3() {
        val builder = GlobBuilder.new("a*b*c")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("abc"))
        check(strategic.isMatch("abc"))
        check(set.isMatch("abc"))
    }

    @kotlin.test.Test
    public fun match4() {
        val builder = GlobBuilder.new("a*b*c")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("a_b_c"))
        check(strategic.isMatch("a_b_c"))
        check(set.isMatch("a_b_c"))
    }

    @kotlin.test.Test
    public fun match5() {
        val builder = GlobBuilder.new("a*b*c")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("a___b___c"))
        check(strategic.isMatch("a___b___c"))
        check(set.isMatch("a___b___c"))
    }

    @kotlin.test.Test
    public fun match6() {
        val builder = GlobBuilder.new("abc*abc*abc")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("abcabcabcabcabcabcabc"))
        check(strategic.isMatch("abcabcabcabcabcabcabc"))
        check(set.isMatch("abcabcabcabcabcabcabc"))
    }

    @kotlin.test.Test
    public fun match7() {
        val builder = GlobBuilder.new("a*a*a*a*a*a*a*a*a")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"))
        check(strategic.isMatch("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"))
        check(set.isMatch("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"))
    }

    @kotlin.test.Test
    public fun match8() {
        val builder = GlobBuilder.new("a*b[xyz]c*d")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("abxcdbxcddd"))
        check(strategic.isMatch("abxcdbxcddd"))
        check(set.isMatch("abxcdbxcddd"))
    }

    @kotlin.test.Test
    public fun match9() {
        val builder = GlobBuilder.new("*.rs")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch(".rs"))
        check(strategic.isMatch(".rs"))
        check(set.isMatch(".rs"))
    }

    @kotlin.test.Test
    public fun match10() {
        val builder = GlobBuilder.new("☃")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("☃"))
        check(strategic.isMatch("☃"))
        check(set.isMatch("☃"))
    }

    @kotlin.test.Test
    public fun matchrec1() {
        val builder = GlobBuilder.new("some/**/needle.txt")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("some/needle.txt"))
        check(strategic.isMatch("some/needle.txt"))
        check(set.isMatch("some/needle.txt"))
    }

    @kotlin.test.Test
    public fun matchrec2() {
        val builder = GlobBuilder.new("some/**/needle.txt")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("some/one/needle.txt"))
        check(strategic.isMatch("some/one/needle.txt"))
        check(set.isMatch("some/one/needle.txt"))
    }

    @kotlin.test.Test
    public fun matchrec3() {
        val builder = GlobBuilder.new("some/**/needle.txt")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("some/one/two/needle.txt"))
        check(strategic.isMatch("some/one/two/needle.txt"))
        check(set.isMatch("some/one/two/needle.txt"))
    }

    @kotlin.test.Test
    public fun matchrec4() {
        val builder = GlobBuilder.new("some/**/needle.txt")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("some/other/needle.txt"))
        check(strategic.isMatch("some/other/needle.txt"))
        check(set.isMatch("some/other/needle.txt"))
    }

    @kotlin.test.Test
    public fun matchrec5() {
        val builder = GlobBuilder.new("**")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("abcde"))
        check(strategic.isMatch("abcde"))
        check(set.isMatch("abcde"))
    }

    @kotlin.test.Test
    public fun matchrec6() {
        val builder = GlobBuilder.new("**")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch(""))
        check(strategic.isMatch(""))
        check(set.isMatch(""))
    }

    @kotlin.test.Test
    public fun matchrec7() {
        val builder = GlobBuilder.new("**")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch(".asdf"))
        check(strategic.isMatch(".asdf"))
        check(set.isMatch(".asdf"))
    }

    @kotlin.test.Test
    public fun matchrec8() {
        val builder = GlobBuilder.new("**")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("/x/.asdf"))
        check(strategic.isMatch("/x/.asdf"))
        check(set.isMatch("/x/.asdf"))
    }

    @kotlin.test.Test
    public fun matchrec9() {
        val builder = GlobBuilder.new("some/**/**/needle.txt")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("some/needle.txt"))
        check(strategic.isMatch("some/needle.txt"))
        check(set.isMatch("some/needle.txt"))
    }

    @kotlin.test.Test
    public fun matchrec10() {
        val builder = GlobBuilder.new("some/**/**/needle.txt")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("some/one/needle.txt"))
        check(strategic.isMatch("some/one/needle.txt"))
        check(set.isMatch("some/one/needle.txt"))
    }

    @kotlin.test.Test
    public fun matchrec11() {
        val builder = GlobBuilder.new("some/**/**/needle.txt")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("some/one/two/needle.txt"))
        check(strategic.isMatch("some/one/two/needle.txt"))
        check(set.isMatch("some/one/two/needle.txt"))
    }

    @kotlin.test.Test
    public fun matchrec12() {
        val builder = GlobBuilder.new("some/**/**/needle.txt")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("some/other/needle.txt"))
        check(strategic.isMatch("some/other/needle.txt"))
        check(set.isMatch("some/other/needle.txt"))
    }

    @kotlin.test.Test
    public fun matchrec13() {
        val builder = GlobBuilder.new("**/test")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("one/two/test"))
        check(strategic.isMatch("one/two/test"))
        check(set.isMatch("one/two/test"))
    }

    @kotlin.test.Test
    public fun matchrec14() {
        val builder = GlobBuilder.new("**/test")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("one/test"))
        check(strategic.isMatch("one/test"))
        check(set.isMatch("one/test"))
    }

    @kotlin.test.Test
    public fun matchrec15() {
        val builder = GlobBuilder.new("**/test")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("test"))
        check(strategic.isMatch("test"))
        check(set.isMatch("test"))
    }

    @kotlin.test.Test
    public fun matchrec16() {
        val builder = GlobBuilder.new("/**/test")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("/one/two/test"))
        check(strategic.isMatch("/one/two/test"))
        check(set.isMatch("/one/two/test"))
    }

    @kotlin.test.Test
    public fun matchrec17() {
        val builder = GlobBuilder.new("/**/test")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("/one/test"))
        check(strategic.isMatch("/one/test"))
        check(set.isMatch("/one/test"))
    }

    @kotlin.test.Test
    public fun matchrec18() {
        val builder = GlobBuilder.new("/**/test")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("/test"))
        check(strategic.isMatch("/test"))
        check(set.isMatch("/test"))
    }

    @kotlin.test.Test
    public fun matchrec19() {
        val builder = GlobBuilder.new("**/.*")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch(".abc"))
        check(strategic.isMatch(".abc"))
        check(set.isMatch(".abc"))
    }

    @kotlin.test.Test
    public fun matchrec20() {
        val builder = GlobBuilder.new("**/.*")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("abc/.abc"))
        check(strategic.isMatch("abc/.abc"))
        check(set.isMatch("abc/.abc"))
    }

    @kotlin.test.Test
    public fun matchrec21() {
        val builder = GlobBuilder.new("**/foo/bar")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("foo/bar"))
        check(strategic.isMatch("foo/bar"))
        check(set.isMatch("foo/bar"))
    }

    @kotlin.test.Test
    public fun matchrec22() {
        val builder = GlobBuilder.new(".*/**")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch(".abc/abc"))
        check(strategic.isMatch(".abc/abc"))
        check(set.isMatch(".abc/abc"))
    }

    @kotlin.test.Test
    public fun matchrec23() {
        val builder = GlobBuilder.new("test/**")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("test/"))
        check(strategic.isMatch("test/"))
        check(set.isMatch("test/"))
    }

    @kotlin.test.Test
    public fun matchrec24() {
        val builder = GlobBuilder.new("test/**")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("test/one"))
        check(strategic.isMatch("test/one"))
        check(set.isMatch("test/one"))
    }

    @kotlin.test.Test
    public fun matchrec25() {
        val builder = GlobBuilder.new("test/**")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("test/one/two"))
        check(strategic.isMatch("test/one/two"))
        check(set.isMatch("test/one/two"))
    }

    @kotlin.test.Test
    public fun matchrec26() {
        val builder = GlobBuilder.new("some/*/needle.txt")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("some/one/needle.txt"))
        check(strategic.isMatch("some/one/needle.txt"))
        check(set.isMatch("some/one/needle.txt"))
    }

    @kotlin.test.Test
    public fun matchrange1() {
        val builder = GlobBuilder.new("a[0-9]b")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("a0b"))
        check(strategic.isMatch("a0b"))
        check(set.isMatch("a0b"))
    }

    @kotlin.test.Test
    public fun matchrange2() {
        val builder = GlobBuilder.new("a[0-9]b")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("a9b"))
        check(strategic.isMatch("a9b"))
        check(set.isMatch("a9b"))
    }

    @kotlin.test.Test
    public fun matchrange3() {
        val builder = GlobBuilder.new("a[!0-9]b")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("a_b"))
        check(strategic.isMatch("a_b"))
        check(set.isMatch("a_b"))
    }

    @kotlin.test.Test
    public fun matchrange4() {
        val builder = GlobBuilder.new("[a-z123]")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("1"))
        check(strategic.isMatch("1"))
        check(set.isMatch("1"))
    }

    @kotlin.test.Test
    public fun matchrange5() {
        val builder = GlobBuilder.new("[1a-z23]")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("1"))
        check(strategic.isMatch("1"))
        check(set.isMatch("1"))
    }

    @kotlin.test.Test
    public fun matchrange6() {
        val builder = GlobBuilder.new("[123a-z]")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("1"))
        check(strategic.isMatch("1"))
        check(set.isMatch("1"))
    }

    @kotlin.test.Test
    public fun matchrange7() {
        val builder = GlobBuilder.new("[abc-]")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("-"))
        check(strategic.isMatch("-"))
        check(set.isMatch("-"))
    }

    @kotlin.test.Test
    public fun matchrange8() {
        val builder = GlobBuilder.new("[-abc]")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("-"))
        check(strategic.isMatch("-"))
        check(set.isMatch("-"))
    }

    @kotlin.test.Test
    public fun matchrange9() {
        val builder = GlobBuilder.new("[-a-c]")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("b"))
        check(strategic.isMatch("b"))
        check(set.isMatch("b"))
    }

    @kotlin.test.Test
    public fun matchrange10() {
        val builder = GlobBuilder.new("[a-c-]")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("b"))
        check(strategic.isMatch("b"))
        check(set.isMatch("b"))
    }

    @kotlin.test.Test
    public fun matchrange11() {
        val builder = GlobBuilder.new("[-]")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("-"))
        check(strategic.isMatch("-"))
        check(set.isMatch("-"))
    }

    @kotlin.test.Test
    public fun matchrange12() {
        val builder = GlobBuilder.new("a[^0-9]b")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("a_b"))
        check(strategic.isMatch("a_b"))
        check(set.isMatch("a_b"))
    }

    @kotlin.test.Test
    public fun matchpat1() {
        val builder = GlobBuilder.new("*hello.txt")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("hello.txt"))
        check(strategic.isMatch("hello.txt"))
        check(set.isMatch("hello.txt"))
    }

    @kotlin.test.Test
    public fun matchpat2() {
        val builder = GlobBuilder.new("*hello.txt")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("gareth_says_hello.txt"))
        check(strategic.isMatch("gareth_says_hello.txt"))
        check(set.isMatch("gareth_says_hello.txt"))
    }

    @kotlin.test.Test
    public fun matchpat3() {
        val builder = GlobBuilder.new("*hello.txt")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("some/path/to/hello.txt"))
        check(strategic.isMatch("some/path/to/hello.txt"))
        check(set.isMatch("some/path/to/hello.txt"))
    }

    @kotlin.test.Test
    public fun matchpat4() {
        val builder = GlobBuilder.new("*hello.txt")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("some\\path\\to\\hello.txt"))
        check(strategic.isMatch("some\\path\\to\\hello.txt"))
        check(set.isMatch("some\\path\\to\\hello.txt"))
    }

    @kotlin.test.Test
    public fun matchpat5() {
        val builder = GlobBuilder.new("*hello.txt")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("/an/absolute/path/to/hello.txt"))
        check(strategic.isMatch("/an/absolute/path/to/hello.txt"))
        check(set.isMatch("/an/absolute/path/to/hello.txt"))
    }

    @kotlin.test.Test
    public fun matchpat6() {
        val builder = GlobBuilder.new("*some/path/to/hello.txt")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("some/path/to/hello.txt"))
        check(strategic.isMatch("some/path/to/hello.txt"))
        check(set.isMatch("some/path/to/hello.txt"))
    }

    @kotlin.test.Test
    public fun matchpat7() {
        val builder = GlobBuilder.new("*some/path/to/hello.txt")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("a/bigger/some/path/to/hello.txt"))
        check(strategic.isMatch("a/bigger/some/path/to/hello.txt"))
        check(set.isMatch("a/bigger/some/path/to/hello.txt"))
    }

    @kotlin.test.Test
    public fun matchescape() {
        val builder = GlobBuilder.new("_[[]_[]]_[?]_[*]_!_")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("_[_]_?_*_!_"))
        check(strategic.isMatch("_[_]_?_*_!_"))
        check(set.isMatch("_[_]_?_*_!_"))
    }

    @kotlin.test.Test
    public fun matchcasei1() {
        val builder = GlobBuilder.new("aBcDeFg")
        when (val matchVal = CASEI.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = CASEI.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = CASEI.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = CASEI.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("aBcDeFg"))
        check(strategic.isMatch("aBcDeFg"))
        check(set.isMatch("aBcDeFg"))
    }

    @kotlin.test.Test
    public fun matchcasei2() {
        val builder = GlobBuilder.new("aBcDeFg")
        when (val matchVal = CASEI.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = CASEI.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = CASEI.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = CASEI.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("abcdefg"))
        check(strategic.isMatch("abcdefg"))
        check(set.isMatch("abcdefg"))
    }

    @kotlin.test.Test
    public fun matchcasei3() {
        val builder = GlobBuilder.new("aBcDeFg")
        when (val matchVal = CASEI.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = CASEI.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = CASEI.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = CASEI.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("ABCDEFG"))
        check(strategic.isMatch("ABCDEFG"))
        check(set.isMatch("ABCDEFG"))
    }

    @kotlin.test.Test
    public fun matchcasei4() {
        val builder = GlobBuilder.new("aBcDeFg")
        when (val matchVal = CASEI.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = CASEI.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = CASEI.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = CASEI.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("AbCdEfG"))
        check(strategic.isMatch("AbCdEfG"))
        check(set.isMatch("AbCdEfG"))
    }

    @kotlin.test.Test
    public fun matchalt1() {
        val builder = GlobBuilder.new("a,b")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("a,b"))
        check(strategic.isMatch("a,b"))
        check(set.isMatch("a,b"))
    }

    @kotlin.test.Test
    public fun matchalt2() {
        val builder = GlobBuilder.new(",")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch(","))
        check(strategic.isMatch(","))
        check(set.isMatch(","))
    }

    @kotlin.test.Test
    public fun matchalt3() {
        val builder = GlobBuilder.new("{a,b}")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("a"))
        check(strategic.isMatch("a"))
        check(set.isMatch("a"))
    }

    @kotlin.test.Test
    public fun matchalt4() {
        val builder = GlobBuilder.new("{a,b}")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("b"))
        check(strategic.isMatch("b"))
        check(set.isMatch("b"))
    }

    @kotlin.test.Test
    public fun matchalt5() {
        val builder = GlobBuilder.new("{**/src/**,foo}")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("abc/src/bar"))
        check(strategic.isMatch("abc/src/bar"))
        check(set.isMatch("abc/src/bar"))
    }

    @kotlin.test.Test
    public fun matchalt6() {
        val builder = GlobBuilder.new("{**/src/**,foo}")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("foo"))
        check(strategic.isMatch("foo"))
        check(set.isMatch("foo"))
    }

    @kotlin.test.Test
    public fun matchalt7() {
        val builder = GlobBuilder.new("{[}],foo}")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("}"))
        check(strategic.isMatch("}"))
        check(set.isMatch("}"))
    }

    @kotlin.test.Test
    public fun matchalt8() {
        val builder = GlobBuilder.new("{foo}")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("foo"))
        check(strategic.isMatch("foo"))
        check(set.isMatch("foo"))
    }

    @kotlin.test.Test
    public fun matchalt9() {
        val builder = GlobBuilder.new("{}")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch(""))
        check(strategic.isMatch(""))
        check(set.isMatch(""))
    }

    @kotlin.test.Test
    public fun matchalt10() {
        val builder = GlobBuilder.new("{,}")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch(""))
        check(strategic.isMatch(""))
        check(set.isMatch(""))
    }

    @kotlin.test.Test
    public fun matchalt11() {
        val builder = GlobBuilder.new("{*.foo,*.bar,*.wat}")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("test.foo"))
        check(strategic.isMatch("test.foo"))
        check(set.isMatch("test.foo"))
    }

    @kotlin.test.Test
    public fun matchalt12() {
        val builder = GlobBuilder.new("{*.foo,*.bar,*.wat}")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("test.bar"))
        check(strategic.isMatch("test.bar"))
        check(set.isMatch("test.bar"))
    }

    @kotlin.test.Test
    public fun matchalt13() {
        val builder = GlobBuilder.new("{*.foo,*.bar,*.wat}")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("test.wat"))
        check(strategic.isMatch("test.wat"))
        check(set.isMatch("test.wat"))
    }

    @kotlin.test.Test
    public fun matchalt14() {
        val builder = GlobBuilder.new("foo{,.txt}")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("foo.txt"))
        check(strategic.isMatch("foo.txt"))
        check(set.isMatch("foo.txt"))
    }

    @kotlin.test.Test
    public fun matchalt15() {
        val builder = GlobBuilder.new("foo{,.txt}")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch("foo"))
        check(!strategic.isMatch("foo"))
        check(!set.isMatch("foo"))
    }

    @kotlin.test.Test
    public fun matchalt16() {
        val builder = GlobBuilder.new("foo{,.txt}")
        when (val matchVal = EALTRE.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = EALTRE.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = EALTRE.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = EALTRE.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("foo"))
        check(strategic.isMatch("foo"))
        check(set.isMatch("foo"))
    }

    @kotlin.test.Test
    public fun matchalt17() {
        val builder = GlobBuilder.new("{a,b{c,d}}")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("bc"))
        check(strategic.isMatch("bc"))
        check(set.isMatch("bc"))
    }

    @kotlin.test.Test
    public fun matchalt18() {
        val builder = GlobBuilder.new("{a,b{c,d}}")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("bd"))
        check(strategic.isMatch("bd"))
        check(set.isMatch("bd"))
    }

    @kotlin.test.Test
    public fun matchalt19() {
        val builder = GlobBuilder.new("{a,b{c,d}}")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("a"))
        check(strategic.isMatch("a"))
        check(set.isMatch("a"))
    }

    @kotlin.test.Test
    public fun matchslash1() {
        val builder = GlobBuilder.new("abc/def")
        when (val matchVal = SLASHLIT.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = SLASHLIT.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = SLASHLIT.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = SLASHLIT.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("abc/def"))
        check(strategic.isMatch("abc/def"))
        check(set.isMatch("abc/def"))
    }

    @kotlin.test.Test
    public fun matchslash3() {
        val builder = GlobBuilder.new("abc*def")
        when (val matchVal = SLASHLIT.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = SLASHLIT.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = SLASHLIT.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = SLASHLIT.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch("abc/def"))
        check(!strategic.isMatch("abc/def"))
        check(!set.isMatch("abc/def"))
    }

    @kotlin.test.Test
    public fun matchslash4() {
        val builder = GlobBuilder.new("abc[/]def")
        when (val matchVal = SLASHLIT.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = SLASHLIT.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = SLASHLIT.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = SLASHLIT.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("abc/def"))
        check(strategic.isMatch("abc/def"))
        check(set.isMatch("abc/def"))
    }

    @kotlin.test.Test
    public fun matchbackslash1() {
        val builder = GlobBuilder.new("\\[")
        when (val matchVal = BSESC.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = BSESC.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = BSESC.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = BSESC.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("["))
        check(strategic.isMatch("["))
        check(set.isMatch("["))
    }

    @kotlin.test.Test
    public fun matchbackslash2() {
        val builder = GlobBuilder.new("\\?")
        when (val matchVal = BSESC.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = BSESC.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = BSESC.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = BSESC.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("?"))
        check(strategic.isMatch("?"))
        check(set.isMatch("?"))
    }

    @kotlin.test.Test
    public fun matchbackslash3() {
        val builder = GlobBuilder.new("\\*")
        when (val matchVal = BSESC.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = BSESC.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = BSESC.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = BSESC.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("*"))
        check(strategic.isMatch("*"))
        check(set.isMatch("*"))
    }

    @kotlin.test.Test
    public fun matchbackslash4() {
        val builder = GlobBuilder.new("\\[a-z]")
        when (val matchVal = NOBSESC.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = NOBSESC.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = NOBSESC.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = NOBSESC.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("\\a"))
        check(strategic.isMatch("\\a"))
        check(set.isMatch("\\a"))
    }

    @kotlin.test.Test
    public fun matchbackslash5() {
        val builder = GlobBuilder.new("\\?")
        when (val matchVal = NOBSESC.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = NOBSESC.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = NOBSESC.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = NOBSESC.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("\\a"))
        check(strategic.isMatch("\\a"))
        check(set.isMatch("\\a"))
    }

    @kotlin.test.Test
    public fun matchbackslash6() {
        val builder = GlobBuilder.new("\\*")
        when (val matchVal = NOBSESC.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = NOBSESC.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = NOBSESC.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = NOBSESC.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(matcher.isMatch("\\\\"))
        check(strategic.isMatch("\\\\"))
        check(set.isMatch("\\\\"))
    }

    @kotlin.test.Test
    public fun matchnot1() {
        val builder = GlobBuilder.new("a*b*c")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch("abcd"))
        check(!strategic.isMatch("abcd"))
        check(!set.isMatch("abcd"))
    }

    @kotlin.test.Test
    public fun matchnot2() {
        val builder = GlobBuilder.new("abc*abc*abc")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch("abcabcabcabcabcabcabca"))
        check(!strategic.isMatch("abcabcabcabcabcabcabca"))
        check(!set.isMatch("abcabcabcabcabcabcabca"))
    }

    @kotlin.test.Test
    public fun matchnot3() {
        val builder = GlobBuilder.new("some/**/needle.txt")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch("some/other/notthis.txt"))
        check(!strategic.isMatch("some/other/notthis.txt"))
        check(!set.isMatch("some/other/notthis.txt"))
    }

    @kotlin.test.Test
    public fun matchnot4() {
        val builder = GlobBuilder.new("some/**/**/needle.txt")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch("some/other/notthis.txt"))
        check(!strategic.isMatch("some/other/notthis.txt"))
        check(!set.isMatch("some/other/notthis.txt"))
    }

    @kotlin.test.Test
    public fun matchnot5() {
        val builder = GlobBuilder.new("/**/test")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch("test"))
        check(!strategic.isMatch("test"))
        check(!set.isMatch("test"))
    }

    @kotlin.test.Test
    public fun matchnot6() {
        val builder = GlobBuilder.new("/**/test")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch("/one/notthis"))
        check(!strategic.isMatch("/one/notthis"))
        check(!set.isMatch("/one/notthis"))
    }

    @kotlin.test.Test
    public fun matchnot7() {
        val builder = GlobBuilder.new("/**/test")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch("/notthis"))
        check(!strategic.isMatch("/notthis"))
        check(!set.isMatch("/notthis"))
    }

    @kotlin.test.Test
    public fun matchnot8() {
        val builder = GlobBuilder.new("**/.*")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch("ab.c"))
        check(!strategic.isMatch("ab.c"))
        check(!set.isMatch("ab.c"))
    }

    @kotlin.test.Test
    public fun matchnot9() {
        val builder = GlobBuilder.new("**/.*")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch("abc/ab.c"))
        check(!strategic.isMatch("abc/ab.c"))
        check(!set.isMatch("abc/ab.c"))
    }

    @kotlin.test.Test
    public fun matchnot10() {
        val builder = GlobBuilder.new(".*/**")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch("a.bc"))
        check(!strategic.isMatch("a.bc"))
        check(!set.isMatch("a.bc"))
    }

    @kotlin.test.Test
    public fun matchnot11() {
        val builder = GlobBuilder.new(".*/**")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch("abc/a.bc"))
        check(!strategic.isMatch("abc/a.bc"))
        check(!set.isMatch("abc/a.bc"))
    }

    @kotlin.test.Test
    public fun matchnot12() {
        val builder = GlobBuilder.new("a[0-9]b")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch("a_b"))
        check(!strategic.isMatch("a_b"))
        check(!set.isMatch("a_b"))
    }

    @kotlin.test.Test
    public fun matchnot13() {
        val builder = GlobBuilder.new("a[!0-9]b")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch("a0b"))
        check(!strategic.isMatch("a0b"))
        check(!set.isMatch("a0b"))
    }

    @kotlin.test.Test
    public fun matchnot14() {
        val builder = GlobBuilder.new("a[!0-9]b")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch("a9b"))
        check(!strategic.isMatch("a9b"))
        check(!set.isMatch("a9b"))
    }

    @kotlin.test.Test
    public fun matchnot15() {
        val builder = GlobBuilder.new("[!-]")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch("-"))
        check(!strategic.isMatch("-"))
        check(!set.isMatch("-"))
    }

    @kotlin.test.Test
    public fun matchnot16() {
        val builder = GlobBuilder.new("*hello.txt")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch("hello.txt-and-then-some"))
        check(!strategic.isMatch("hello.txt-and-then-some"))
        check(!set.isMatch("hello.txt-and-then-some"))
    }

    @kotlin.test.Test
    public fun matchnot17() {
        val builder = GlobBuilder.new("*hello.txt")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch("goodbye.txt"))
        check(!strategic.isMatch("goodbye.txt"))
        check(!set.isMatch("goodbye.txt"))
    }

    @kotlin.test.Test
    public fun matchnot18() {
        val builder = GlobBuilder.new("*some/path/to/hello.txt")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch("some/path/to/hello.txt-and-then-some"))
        check(!strategic.isMatch("some/path/to/hello.txt-and-then-some"))
        check(!set.isMatch("some/path/to/hello.txt-and-then-some"))
    }

    @kotlin.test.Test
    public fun matchnot19() {
        val builder = GlobBuilder.new("*some/path/to/hello.txt")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch("some/other/path/to/hello.txt"))
        check(!strategic.isMatch("some/other/path/to/hello.txt"))
        check(!set.isMatch("some/other/path/to/hello.txt"))
    }

    @kotlin.test.Test
    public fun matchnot20() {
        val builder = GlobBuilder.new("a")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch("foo/a"))
        check(!strategic.isMatch("foo/a"))
        check(!set.isMatch("foo/a"))
    }

    @kotlin.test.Test
    public fun matchnot21() {
        val builder = GlobBuilder.new("./foo")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch("foo"))
        check(!strategic.isMatch("foo"))
        check(!set.isMatch("foo"))
    }

    @kotlin.test.Test
    public fun matchnot22() {
        val builder = GlobBuilder.new("**/foo")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch("foofoo"))
        check(!strategic.isMatch("foofoo"))
        check(!set.isMatch("foofoo"))
    }

    @kotlin.test.Test
    public fun matchnot23() {
        val builder = GlobBuilder.new("**/foo/bar")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch("foofoo/bar"))
        check(!strategic.isMatch("foofoo/bar"))
        check(!set.isMatch("foofoo/bar"))
    }

    @kotlin.test.Test
    public fun matchnot24() {
        val builder = GlobBuilder.new("/*.c")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch("mozilla-sha1/sha1.c"))
        check(!strategic.isMatch("mozilla-sha1/sha1.c"))
        check(!set.isMatch("mozilla-sha1/sha1.c"))
    }

    @kotlin.test.Test
    public fun matchnot25() {
        val builder = GlobBuilder.new("*.c")
        when (val matchVal = SLASHLIT.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = SLASHLIT.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = SLASHLIT.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = SLASHLIT.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch("mozilla-sha1/sha1.c"))
        check(!strategic.isMatch("mozilla-sha1/sha1.c"))
        check(!set.isMatch("mozilla-sha1/sha1.c"))
    }

    @kotlin.test.Test
    public fun matchnot26() {
        val builder = GlobBuilder.new("**/m4/ltoptions.m4")
        when (val matchVal = SLASHLIT.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = SLASHLIT.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = SLASHLIT.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = SLASHLIT.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch("csharp/src/packages/repositories.config"))
        check(!strategic.isMatch("csharp/src/packages/repositories.config"))
        check(!set.isMatch("csharp/src/packages/repositories.config"))
    }

    @kotlin.test.Test
    public fun matchnot27() {
        val builder = GlobBuilder.new("a[^0-9]b")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch("a0b"))
        check(!strategic.isMatch("a0b"))
        check(!set.isMatch("a0b"))
    }

    @kotlin.test.Test
    public fun matchnot28() {
        val builder = GlobBuilder.new("a[^0-9]b")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch("a9b"))
        check(!strategic.isMatch("a9b"))
        check(!set.isMatch("a9b"))
    }

    @kotlin.test.Test
    public fun matchnot29() {
        val builder = GlobBuilder.new("[^-]")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch("-"))
        check(!strategic.isMatch("-"))
        check(!set.isMatch("-"))
    }

    @kotlin.test.Test
    public fun matchnot30() {
        val builder = GlobBuilder.new("some/*/needle.txt")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch("some/needle.txt"))
        check(!strategic.isMatch("some/needle.txt"))
        check(!set.isMatch("some/needle.txt"))
    }

    @kotlin.test.Test
    public fun matchrec31() {
        val builder = GlobBuilder.new("some/*/needle.txt")
        when (val matchVal = SLASHLIT.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = SLASHLIT.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = SLASHLIT.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = SLASHLIT.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch("some/one/two/needle.txt"))
        check(!strategic.isMatch("some/one/two/needle.txt"))
        check(!set.isMatch("some/one/two/needle.txt"))
    }

    @kotlin.test.Test
    public fun matchrec32() {
        val builder = GlobBuilder.new("some/*/needle.txt")
        when (val matchVal = SLASHLIT.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = SLASHLIT.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = SLASHLIT.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = SLASHLIT.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch("some/one/two/three/needle.txt"))
        check(!strategic.isMatch("some/one/two/three/needle.txt"))
        check(!set.isMatch("some/one/two/three/needle.txt"))
    }

    @kotlin.test.Test
    public fun matchrec33() {
        val builder = GlobBuilder.new(".*/**")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch(".abc"))
        check(!strategic.isMatch(".abc"))
        check(!set.isMatch(".abc"))
    }

    @kotlin.test.Test
    public fun matchrec34() {
        val builder = GlobBuilder.new("foo/**")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        val matcher = pat.compileMatcher()
        val strategic = pat.compileStrategicMatcher()
        val set = GlobSetBuilder.new().add(pat).build().unwrap()
        check(!matcher.isMatch("foo"))
        check(!strategic.isMatch("foo"))
        check(!set.isMatch("foo"))
    }

    @kotlin.test.Test
    public fun extractLit1() {
        val builder = GlobBuilder.new("foo")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(s("foo") == pat.literal())
    }

    @kotlin.test.Test
    public fun extractLit2() {
        val builder = GlobBuilder.new("foo")
        when (val matchVal = CASEI.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = CASEI.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = CASEI.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = CASEI.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(null == pat.literal())
    }

    @kotlin.test.Test
    public fun extractLit3() {
        val builder = GlobBuilder.new("/foo")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(s("/foo") == pat.literal())
    }

    @kotlin.test.Test
    public fun extractLit4() {
        val builder = GlobBuilder.new("/foo/")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(s("/foo/") == pat.literal())
    }

    @kotlin.test.Test
    public fun extractLit5() {
        val builder = GlobBuilder.new("/foo/bar")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(s("/foo/bar") == pat.literal())
    }

    @kotlin.test.Test
    public fun extractLit6() {
        val builder = GlobBuilder.new("*.foo")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(null == pat.literal())
    }

    @kotlin.test.Test
    public fun extractLit7() {
        val builder = GlobBuilder.new("foo/bar")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(s("foo/bar") == pat.literal())
    }

    @kotlin.test.Test
    public fun extractLit8() {
        val builder = GlobBuilder.new("**/foo/bar")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(null == pat.literal())
    }

    @kotlin.test.Test
    public fun extractBasetoks1() {
        val builder = GlobBuilder.new("**/foo")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(Vec.from(listOf(Literal('f'), Literal('o'), Literal('o'))) == pat.basenameTokens())
    }

    @kotlin.test.Test
    public fun extractBasetoks2() {
        val builder = GlobBuilder.new("**/foo")
        when (val matchVal = CASEI.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = CASEI.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = CASEI.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = CASEI.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(null == pat.basenameTokens())
    }

    @kotlin.test.Test
    public fun extractBasetoks3() {
        val builder = GlobBuilder.new("**/foo")
        when (val matchVal = SLASHLIT.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = SLASHLIT.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = SLASHLIT.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = SLASHLIT.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(Vec.from(listOf(Literal('f'), Literal('o'), Literal('o'))) == pat.basenameTokens())
    }

    @kotlin.test.Test
    public fun extractBasetoks4() {
        val builder = GlobBuilder.new("*foo")
        when (val matchVal = SLASHLIT.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = SLASHLIT.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = SLASHLIT.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = SLASHLIT.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(null == pat.basenameTokens())
    }

    @kotlin.test.Test
    public fun extractBasetoks5() {
        val builder = GlobBuilder.new("*foo")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(null == pat.basenameTokens())
    }

    @kotlin.test.Test
    public fun extractBasetoks6() {
        val builder = GlobBuilder.new("**/fo*o")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(null == pat.basenameTokens())
    }

    @kotlin.test.Test
    public fun extractBasetoks7() {
        val builder = GlobBuilder.new("**/fo*o")
        when (val matchVal = SLASHLIT.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = SLASHLIT.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = SLASHLIT.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = SLASHLIT.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(Vec.from(listOf(Literal('f'), Literal('o'), ZeroOrMore, Literal('o'))) == pat.basenameTokens())
    }

    @kotlin.test.Test
    public fun extractExt1() {
        val builder = GlobBuilder.new("**/*.rs")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(s(".rs") == pat.ext())
    }

    @kotlin.test.Test
    public fun extractExt2() {
        val builder = GlobBuilder.new("**/*.rs.bak")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(null == pat.ext())
    }

    @kotlin.test.Test
    public fun extractExt3() {
        val builder = GlobBuilder.new("*.rs")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(s(".rs") == pat.ext())
    }

    @kotlin.test.Test
    public fun extractExt4() {
        val builder = GlobBuilder.new("a*.rs")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(null == pat.ext())
    }

    @kotlin.test.Test
    public fun extractExt5() {
        val builder = GlobBuilder.new("/*.c")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(null == pat.ext())
    }

    @kotlin.test.Test
    public fun extractExt6() {
        val builder = GlobBuilder.new("*.c")
        when (val matchVal = SLASHLIT.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = SLASHLIT.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = SLASHLIT.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = SLASHLIT.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(null == pat.ext())
    }

    @kotlin.test.Test
    public fun extractExt7() {
        val builder = GlobBuilder.new("*.c")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(s(".c") == pat.ext())
    }

    @kotlin.test.Test
    public fun extractReqExt1() {
        val builder = GlobBuilder.new("*.rs")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(s(".rs") == pat.requiredExt())
    }

    @kotlin.test.Test
    public fun extractReqExt2() {
        val builder = GlobBuilder.new("/foo/bar/*.rs")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(s(".rs") == pat.requiredExt())
    }

    @kotlin.test.Test
    public fun extractReqExt3() {
        val builder = GlobBuilder.new("/foo/bar/*.rs")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(s(".rs") == pat.requiredExt())
    }

    @kotlin.test.Test
    public fun extractReqExt4() {
        val builder = GlobBuilder.new("/foo/bar/.rs")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(s(".rs") == pat.requiredExt())
    }

    @kotlin.test.Test
    public fun extractReqExt5() {
        val builder = GlobBuilder.new(".rs")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(s(".rs") == pat.requiredExt())
    }

    @kotlin.test.Test
    public fun extractReqExt6() {
        val builder = GlobBuilder.new("./rs")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(null == pat.requiredExt())
    }

    @kotlin.test.Test
    public fun extractReqExt7() {
        val builder = GlobBuilder.new("foo")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(null == pat.requiredExt())
    }

    @kotlin.test.Test
    public fun extractReqExt8() {
        val builder = GlobBuilder.new(".foo/")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(null == pat.requiredExt())
    }

    @kotlin.test.Test
    public fun extractReqExt9() {
        val builder = GlobBuilder.new("foo/")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(null == pat.requiredExt())
    }

    @kotlin.test.Test
    public fun extractPrefix1() {
        val builder = GlobBuilder.new("/foo")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(s("/foo") == pat.prefix())
    }

    @kotlin.test.Test
    public fun extractPrefix2() {
        val builder = GlobBuilder.new("/foo/*")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(s("/foo/") == pat.prefix())
    }

    @kotlin.test.Test
    public fun extractPrefix3() {
        val builder = GlobBuilder.new("**/foo")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(null == pat.prefix())
    }

    @kotlin.test.Test
    public fun extractPrefix4() {
        val builder = GlobBuilder.new("foo/**")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(s("foo/") == pat.prefix())
    }

    @kotlin.test.Test
    public fun extractSuffix1() {
        val builder = GlobBuilder.new("**/foo/bar")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(Pair(s("/foo/bar"), true) == pat.suffix())
    }

    @kotlin.test.Test
    public fun extractSuffix2() {
        val builder = GlobBuilder.new("*/foo/bar")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(Pair(s("/foo/bar"), false) == pat.suffix())
    }

    @kotlin.test.Test
    public fun extractSuffix3() {
        val builder = GlobBuilder.new("*/foo/bar")
        when (val matchVal = SLASHLIT.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = SLASHLIT.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = SLASHLIT.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = SLASHLIT.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(null == pat.suffix())
    }

    @kotlin.test.Test
    public fun extractSuffix4() {
        val builder = GlobBuilder.new("foo/bar")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(Pair(s("foo/bar"), false) == pat.suffix())
    }

    @kotlin.test.Test
    public fun extractSuffix5() {
        val builder = GlobBuilder.new("*.foo")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(Pair(s(".foo"), false) == pat.suffix())
    }

    @kotlin.test.Test
    public fun extractSuffix6() {
        val builder = GlobBuilder.new("*.foo")
        when (val matchVal = SLASHLIT.casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = SLASHLIT.litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = SLASHLIT.bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = SLASHLIT.ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(null == pat.suffix())
    }

    @kotlin.test.Test
    public fun extractSuffix7() {
        val builder = GlobBuilder.new("**/*_test")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(Pair(s("_test"), false) == pat.suffix())
    }

    @kotlin.test.Test
    public fun extractBaselit1() {
        val builder = GlobBuilder.new("**/foo")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(s("foo") == pat.basenameLiteral())
    }

    @kotlin.test.Test
    public fun extractBaselit2() {
        val builder = GlobBuilder.new("foo")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(null == pat.basenameLiteral())
    }

    @kotlin.test.Test
    public fun extractBaselit3() {
        val builder = GlobBuilder.new("*foo")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(null == pat.basenameLiteral())
    }

    @kotlin.test.Test
    public fun extractBaselit4() {
        val builder = GlobBuilder.new("*/foo")
        when (val matchVal = Options.default().casei) {
            null -> {}
            else -> {
                val casei = matchVal
                builder.caseInsensitive(casei)
            }
        }
        when (val matchVal1 = Options.default().litsep) {
            null -> {}
            else -> {
                val litsep = matchVal1
                builder.literalSeparator(litsep)
            }
        }
        when (val matchVal2 = Options.default().bsesc) {
            null -> {}
            else -> {
                val bsesc = matchVal2
                builder.backslashEscape(bsesc)
            }
        }
        when (val matchVal3 = Options.default().ealtre) {
            null -> {}
            else -> {
                val ealtre = matchVal3
                builder.emptyAlternates(ealtre)
            }
        }
        val pat = builder.build().unwrap()
        check(null == pat.basenameLiteral())
    }
}

public class GlobInlineTests2 {
    @kotlin.test.Test
    public fun startsWith(needle: List<UByte>, haystack: List<UByte>): Boolean = needle.size <= haystack.size && needle == ((haystack).subList(0, needle.size))

    @kotlin.test.Test
    public fun endsWith(needle: List<UByte>, haystack: List<UByte>): Boolean {
        if (needle.size > haystack.size) {
            return false
        }
        return needle == ((haystack).subList(haystack.size - needle.size, (haystack).size))
    }
}
