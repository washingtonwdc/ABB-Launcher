package com.telafacil.launcher.utils

/**
 * Pure buffer for the senior dialer with undo support after single backspace or full clear,
 * so trembling hands or accidental deletions never lose a partially typed phone number.
 */
class DialerBuffer(private val maxLength: Int = 20) {

    private var current: String = ""
    private val undoStack = ArrayDeque<String>()

    val text: String
        get() = current

    val canUndo: Boolean
        get() = undoStack.isNotEmpty()

    fun append(symbol: String): Boolean {
        if (symbol.isEmpty() || current.length + symbol.length > maxLength) return false
        // '+' só faz sentido como primeiro caractere (código do país) e uma
        // única vez; antes ele podia entrar no meio/fim e gerar número inválido.
        val candidate = current + symbol
        if (!candidate.all { it.isDigit() || it == '*' || it == '#' || it == '+' }) return false
        if (candidate.count { it == '+' } > 1) return false
        if ('+' in candidate && !candidate.startsWith("+")) return false
        current = candidate
        return true
    }

    /** Restaura o número digitado após recriação da tela (rotação/processo). */
    fun restore(saved: String?) {
        current = saved.orEmpty().take(maxLength)
        undoStack.clear()
    }

    fun backspace(): Boolean {
        if (current.isEmpty()) return false
        pushUndoSnapshot(current)
        current = current.substring(0, current.length - 1)
        return true
    }

    fun clearAll(): Boolean {
        if (current.isEmpty()) return false
        pushUndoSnapshot(current)
        current = ""
        return true
    }

    fun undo(): Boolean {
        if (undoStack.isEmpty()) return false
        current = undoStack.removeLast()
        return true
    }

    private fun pushUndoSnapshot(snapshot: String) {
        if (undoStack.size >= 15) {
            undoStack.removeFirst()
        }
        undoStack.addLast(snapshot)
    }
}
