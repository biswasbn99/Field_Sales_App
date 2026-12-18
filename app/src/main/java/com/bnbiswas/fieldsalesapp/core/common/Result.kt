package com.bnbiswas.fieldsalesapp.core.common

sealed interface AppResult<out T> {
    data class Success<T>(val data: T) : AppResult<T>
    data class Error(val error: AppError) : AppResult<Nothing>
}

sealed interface AppError {
    val message: String

    data class Network(override val message: String = "No internet connection") : AppError
    data class Auth(override val message: String = "Session expired. Please log in again.") : AppError
    data class Permission(override val message: String) : AppError
    data class Validation(override val message: String) : AppError
    data class Conflict(override val message: String) : AppError
    data class Unknown(override val message: String = "Something went wrong") : AppError
}
