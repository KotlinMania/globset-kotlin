// port-lint: source serde_impl.rs
package io.github.kotlinmania.globset.serdeimpl

import io.github.kotlinmania.globset.GlobSet
import io.github.kotlinmania.globset.GlobSetBuilder
import io.github.kotlinmania.globset.glob.Glob
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.serde.Deserialize
import io.github.kotlinmania.serde.Deserializer
import io.github.kotlinmania.serde.Serialize
import io.github.kotlinmania.serde.Serializer
import io.github.kotlinmania.serde.de.Error
import io.github.kotlinmania.serde.de.SeqAccess
import io.github.kotlinmania.serde.de.Visitor

public fun <S : Serializer> Glob.serialize(serializer: S): Result<Ok, Error> = serializer.serializeStr(this.glob())

public open class GlobVisitor : Visitor {
    public open fun expecting(formatter: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> = run { formatter.append("a glob pattern"); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }

    public open fun <E> visitStr(v: String): Result<Glob, E> where E : Error = Glob.new(v).mapErr(Error::custom)

    public companion object
}

public fun <D : Deserializer> deserializeGlob(deserializer: D): Result<Glob, Error> = deserializer.deserializeStr(GlobVisitor())

public open class GlobSetVisitor : Visitor {
    public open fun expecting(formatter: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> = run { formatter.append("an array of glob patterns"); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }

    public open fun <A> visitSeq(seq: A): Result<GlobSet, Error> where A : SeqAccess {
        val builder = GlobSetBuilder.new()
        while (true) {
            val matchVal = when (val tryResult = seq.nextElement()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<GlobSet, Error>(tryResult.errValue()) }
            if (matchVal == null) break
            val glob = matchVal
            builder.add(glob)
        }
        return builder.build().mapErr(Error::custom)
    }

    public companion object
}

public fun <D : Deserializer> deserializeGlobSet(deserializer: D): Result<GlobSet, Error> = deserializer.deserializeSeq(GlobSetVisitor())
