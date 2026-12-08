// port-lint: tests glob.rs
package io.github.kotlinmania.globset.glob

import io.github.kotlinmania.globset.GlobSetBuilder
import io.github.kotlinmania.globset.Token.*

public class GlobPosixInlineTests {
    // differs
    @kotlin.test.Test
    public fun matchslash2() {
        val builder = GlobBuilder.new("abc?def")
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
    public fun matchslash5() {
        val builder = GlobBuilder.new("abc\\def")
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
    public fun matchbackslash7() {
        val builder = GlobBuilder.new("\\a")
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
}
