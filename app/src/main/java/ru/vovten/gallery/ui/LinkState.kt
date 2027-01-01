package ru.vovten.gallery.ui

/** The connection check state — only for showing at the bottom of the screen. */
internal sealed class LinkState {
    /** Not checked yet: the person is entering data, the server must not be bothered. */
    object Idle : LinkState()

    object Checking : LinkState()

    object Ok : LinkState()

    class Fail(val text: String) : LinkState()
}
