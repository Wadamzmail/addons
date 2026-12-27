package dev.mutwakil.androidide.computervision.domain.parser

fun interface ValueCleaner {
    fun clean(rawValue: String): String
}
