package com.nakibul.hassan.reelsblocker.core.common.result

/**
 * Typed success/failure for domain operations whose failures are expected and must be handled
 * (e.g. wrong PIN, invalid rule signature). Unexpected failures remain exceptions.
 */
sealed interface Outcome<out T, out E> {
    data class Success<out T>(val value: T) : Outcome<T, Nothing>

    data class Failure<out E>(val error: E) : Outcome<Nothing, E>
}

inline fun <T, E, R> Outcome<T, E>.map(transform: (T) -> R): Outcome<R, E> =
    when (this) {
        is Outcome.Success -> Outcome.Success(transform(value))
        is Outcome.Failure -> this
    }

inline fun <T, E, F> Outcome<T, E>.mapError(transform: (E) -> F): Outcome<T, F> =
    when (this) {
        is Outcome.Success -> this
        is Outcome.Failure -> Outcome.Failure(transform(error))
    }

fun <T, E> Outcome<T, E>.getOrNull(): T? = (this as? Outcome.Success)?.value

inline fun <T, E> Outcome<T, E>.getOrElse(fallback: (E) -> T): T =
    when (this) {
        is Outcome.Success -> value
        is Outcome.Failure -> fallback(error)
    }
