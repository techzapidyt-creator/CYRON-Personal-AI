package com.cyron.MemoryEngine

import java.util.Locale

/**
 * Small, dependency-free expression evaluator used by the offline calculator.
 * Supports + - * / % ^, parentheses, decimals and unary minus.
 */
class OfflineCalculator {

    data class Result(
        val expression: String,
        val value: Double?,
        val formatted: String,
        val error: String? = null,
    )

    fun evaluate(expression: String): Result {
        val cleaned = expression.trim()
        if (cleaned.isEmpty()) {
            return Result(cleaned, null, "", "Enter an expression")
        }
        return try {
            val parser = Parser(cleaned)
            val value = parser.parseExpression()
            parser.expectEnd()
            if (value.isNaN() || value.isInfinite()) {
                Result(cleaned, null, "", "Result is not a finite number")
            } else {
                Result(cleaned, value, format(value))
            }
        } catch (error: IllegalArgumentException) {
            Result(cleaned, null, "", error.message ?: "Invalid expression")
        } catch (error: ArithmeticException) {
            Result(cleaned, null, "", "Cannot divide by zero")
        }
    }

    private fun format(value: Double): String =
        if (value == value.toLong().toDouble()) {
            value.toLong().toString()
        } else {
            String.format(Locale.US, "%.6f", value).trimEnd('0').trimEnd('.')
        }

    private class Parser(private val input: String) {
        private var index = 0

        fun parseExpression(): Double {
            var value = parseTerm()
            while (true) {
                skipSpaces()
                when (peek()) {
                    '+' -> {
                        index++
                        value += parseTerm()
                    }

                    '-' -> {
                        index++
                        value -= parseTerm()
                    }

                    else -> return value
                }
            }
        }

        private fun parseTerm(): Double {
            var value = parseFactor()
            while (true) {
                skipSpaces()
                when (peek()) {
                    '*' -> {
                        index++
                        value *= parseFactor()
                    }

                    '/' -> {
                        index++
                        val divisor = parseFactor()
                        if (divisor == 0.0) throw ArithmeticException("divide by zero")
                        value /= divisor
                    }

                    '%' -> {
                        index++
                        val divisor = parseFactor()
                        if (divisor == 0.0) throw ArithmeticException("divide by zero")
                        value %= divisor
                    }

                    else -> return value
                }
            }
        }

        private fun parseFactor(): Double {
            skipSpaces()
            val base = parseUnary()
            skipSpaces()
            if (peek() == '^') {
                index++
                return Math.pow(base, parseFactor())
            }
            return base
        }

        private fun parseUnary(): Double {
            skipSpaces()
            return when (peek()) {
                '-' -> {
                    index++
                    -parseUnary()
                }

                '+' -> {
                    index++
                    parseUnary()
                }

                '(' -> {
                    index++
                    val value = parseExpression()
                    skipSpaces()
                    if (peek() != ')') throw IllegalArgumentException("Missing closing bracket")
                    index++
                    value
                }

                else -> parseNumber()
            }
        }

        private fun parseNumber(): Double {
            skipSpaces()
            val start = index
            while (index < input.length && (input[index].isDigit() || input[index] == '.')) {
                index++
            }
            if (start == index) throw IllegalArgumentException("Expected a number at position ${start + 1}")
            val token = input.substring(start, index)
            return token.toDoubleOrNull() ?: throw IllegalArgumentException("“$token” is not a number")
        }

        fun expectEnd() {
            skipSpaces()
            if (index < input.length) {
                throw IllegalArgumentException("Unexpected “${input[index]}” at position ${index + 1}")
            }
        }

        private fun peek(): Char = if (index < input.length) input[index] else '\u0000'

        private fun skipSpaces() {
            while (index < input.length && input[index].isWhitespace()) index++
        }
    }
}
