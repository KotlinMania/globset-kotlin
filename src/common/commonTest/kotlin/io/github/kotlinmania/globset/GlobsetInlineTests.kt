package io.github.kotlinmania.globset

import io.github.kotlinmania.globset.glob.Glob
import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.rustlang.core.str.len

// The globset crate provides cross platform single glob and glob set matching.
//
// Glob set matching is the process of matching one or more glob patterns against
// a single candidate path simultaneously, and returning all of the globs that
// matched. For example, given this set of globs:
//
// * `*.rs`
// * `src / lib.rs`
// * `src foo.rs`
//
// and a path `src / bar / baz / foo.rs`, then the set would report the first and third
// globs as matching.
//
// # Example: one glob
//
// This example shows how to match a single glob against a single file path.
//
// ```kotlin
// import glob.Glob
// import io.github.kotlinmania.rustlang.core.result.Result
//
// val glob = when (val tryResult = Glob.new("*.rs")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }.compileMatcher()
// check(glob.isMatch("foo.rs"))
// check(glob.isMatch("foo/bar.rs"))
// check(!glob.isMatch("Cargo.toml"))
// return Result.Ok<Unit, Error>(Unit)
// ```
//
// # Example: configuring a glob matcher
//
// This example shows how to use a `GlobBuilder` to configure aspects of match
// semantics. In this example, we prevent wildcards from matching path separators.
//
// ```kotlin
// import glob.GlobBuilder
// import io.github.kotlinmania.rustlang.core.result.Result
//
// val glob = when (val tryResult = GlobBuilder.new("*.rs").literalSeparator(true).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }.compileMatcher()
// check(glob.isMatch("foo.rs"))
// check(!glob.isMatch("foo/bar.rs"))
// // no longer matches
// check(!glob.isMatch("Cargo.toml"))
// return Result.Ok<Unit, Error>(Unit)
// ```
//
// # Example: match multiple globs at once
//
// This example shows how to match multiple glob patterns at once.
//
// ```kotlin
// import glob.Glob
// import io.github.kotlinmania.rustlang.core.result.Result
//
// var builder = GlobSetBuilder.new()
// // A GlobBuilder can be used to configure each glob's match semantics
// // independently.
// builder.add(when (val tryResult = Glob.new("*.rs")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) })
// builder.add(when (val tryResult = Glob.new("src/lib.rs")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) })
// builder.add(when (val tryResult = Glob.new("src/ ** /foo.rs")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) })
// val set = when (val tryResult = builder.build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
// check(set.matches("src/bar/baz/foo.rs") == Vec.from(listOf(0, 2)))
// return Result.Ok<Unit, Error>(Unit)
// ```
//
// # Syntax
//
// Standard Unix-style glob syntax is supported:
//
// * `?` matches any single character. (If the `literalSeparator` option is
//  enabled, then `?` can never match a path separator.)
// * `*` matches zero or more characters. (If the `literalSeparator` option is
//  enabled, then `*` can never match a path separator.)
// * `* *` recursively matches directories but are only legal in three situations.
//  First, if the glob starts with <code>\*\*&#x2F;</code>, then it matches
//  all directories. For example, <code>\*\*&#x2F;foo</code> matches `foo`
//  and `bar / foo` but not `foo / bar`. Secondly, if the glob ends with
//  <code>&#x2F;\*\*</code>, then it matches all sub-entries. For example,
//  <code>foo&#x2F;\*\*</code> matches `foo / a` and `foo / a / b`, but not `foo`.
//  Thirdly, if the glob contains <code>&#x2F;\*\*&#x2F;</code> anywhere within
//  the pattern, then it matches zero or more directories. Using `* *` anywhere
//  else is illegal (N.B. the glob `* *` is allowed and means "match everything").
// * `( a, b )` matches `a` or `b` where `a` and `b` are arbitrary glob patterns.
//  (N.B. Nesting `( ... )` is not currently allowed.)
// * `[ab]` matches `a` or `b` where `a` and `b` are characters. Use
//  `[!ab]` to match any character except for `a` and `b`.
// * Metacharacters such as `*` and `?` can be escaped with character class
//  notation. e.g., `[*]` matches `*`.
// * When backslash escapes are enabled, a backslash (`\`) will escape all meta
//  characters in a glob. If it precedes a non-meta character, then the slash is
//  ignored. A `\\` will match a literal `\\`. Note that this mode is only
//  enabled on Unix platforms by default, but can be enabled on any platform
//  via the `backslashEscape` setting on `Glob`.
//
// A `GlobBuilder` can be used to prevent wildcards from matching path separators,
// or to enable case insensitive matching.
//
// # Crate Features
//
// This crate includes optional features that can be enabled if necessary.
// These features are not required but may be useful depending on the use case.
//
// The following features are available:
//
// * **arbitrary** -
//  Enabling this feature introduces a public dependency on the
//  [`arbitrary`](https://crates.io/crates/arbitrary)
//  crate. Namely, it implements the `Arbitrary` trait from that crate for the
//  [Glob] type. This feature is disabled by default.

public class GlobsetInlineTests {
    @kotlin.test.Test
    public fun setWorks() {
        val builder = GlobSetBuilder.new()
        builder.add(Glob.new("src/**/*.rs").unwrap())
        builder.add(Glob.new("*.c").unwrap())
        builder.add(Glob.new("src/lib.rs").unwrap())
        val set = builder.build().unwrap()
        check(set.isMatch("foo.c"))
        check(set.isMatch("src/foo.c"))
        check(!set.isMatch("foo.rs"))
        check(!set.isMatch("tests/foo.rs"))
        check(set.isMatch("src/foo.rs"))
        check(set.isMatch("src/grep/src/main.rs"))
        val matches = set.matches("src/lib.rs")
        check(2 == matches.len())
        check(0 == matches.get(0))
        check(2 == matches.get(1))
    }

    @kotlin.test.Test
    public fun emptySetWorks() {
        val set = GlobSetBuilder.new().build().unwrap()
        check(!set.isMatch(""))
        check(!set.isMatch("a"))
        check(set.matchesAll("a"))
    }

    @kotlin.test.Test
    public fun defaultSetIsEmptyWorks() {
        val set: GlobSet = GlobSet.default()
        check(!set.isMatch(""))
        check(!set.isMatch("a"))
    }

    @kotlin.test.Test
    public fun escape() {
        check("foo" == escape("foo"))
        check("foo[*]" == escape("foo*"))
        check("[[][]]" == escape("[]"))
        check("[*][?]" == escape("*?"))
        check("src/[*][*]/[*].rs" == escape("src/**/*.rs"))
        check("bar[[]ab[]]baz" == escape("bar[ab]baz"))
        check("bar[[]!![]]!baz" == escape("bar[!!]!baz"))
    }

    // This tests that regex matching doesn't "remember" the results of
    // previous searches. That is, if any memory is reused from a previous
    // search, then it should be cleared first.
    @kotlin.test.Test
    public fun setDoesNotRemember() {
        val builder = GlobSetBuilder.new()
        builder.add(Glob.new("*foo*").unwrap())
        builder.add(Glob.new("*bar*").unwrap())
        builder.add(Glob.new("*quux*").unwrap())
        val set = builder.build().unwrap()
        val matches = set.matches("ZfooZquuxZ")
        check(2 == matches.len())
        check(0 == matches.get(0))
        check(2 == matches.get(1))
        val matches1 = set.matches("nada")
        check(0 == matches1.len())
    }

    @kotlin.test.Test
    public fun debug() {
        val builder = GlobSetBuilder.new()
        builder.add(Glob.new("*foo*").unwrap())
        builder.add(Glob.new("*bar*").unwrap())
        builder.add(Glob.new("*quux*").unwrap())
        check(RustAllocString.from("$builder") == "GlobSetBuilder { pats: [Glob(\"*foo*\"), Glob(\"*bar*\"), Glob(\"*quux*\")] }")
    }
}
