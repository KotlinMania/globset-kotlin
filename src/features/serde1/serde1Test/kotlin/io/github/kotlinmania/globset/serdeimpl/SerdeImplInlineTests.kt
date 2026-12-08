// port-lint: tests serde_impl.rs
package io.github.kotlinmania.globset.serdeimpl

import io.github.kotlinmania.globset.GlobSet
import io.github.kotlinmania.globset.glob.Glob
import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
import io.github.kotlinmania.serdejson.ToString
import io.github.kotlinmania.serdejson.de.fromStr
import io.github.kotlinmania.serdejson.map.Value
import io.github.kotlinmania.serdejson.value.fromValue

public class SerdeImplInlineTests {
    @kotlin.test.Test
    public fun globDeserializeBorrowed() {
        val string = "{\"markdown\": \"*.md\"}"
        val map: MutableMap<RustAllocString, Glob> = fromStr(string).unwrap()
        check(map["markdown"] == Glob.new("*.md").unwrap())
    }

    @kotlin.test.Test
    public fun globDeserializeOwned() {
        val string = "{\"markdown\": \"*.md\"}"
        val v: Value = fromStr(string).unwrap()
        val map: MutableMap<RustAllocString, Glob> = fromValue(v).unwrap()
        check(map["markdown"] == Glob.new("*.md").unwrap())
    }

    @kotlin.test.Test
    public fun globDeserializeError() {
        val string = "{\"error\": \"[\"}"
        val map = fromStr<MutableMap<RustAllocString, Glob>>(string)
        check(map.isErr())
    }

    @kotlin.test.Test
    public fun globJsonWorks() {
        val testGlob = Glob.new("src/**/*.rs").unwrap()
        val ser = ToString(testGlob).unwrap()
        check(ser == "\"src/**/*.rs\"")
        val de: Glob = fromStr(ser).unwrap()
        check(testGlob == de)
    }

    @kotlin.test.Test
    public fun globSetDeserialize() {
        val j = " [\"src/**/*.rs\", \"README.md\"] "
        val set: GlobSet = fromStr(j).unwrap()
        check(set.isMatch("src/lib.rs"))
        check(!set.isMatch("Cargo.lock"))
    }
}
